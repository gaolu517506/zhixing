package com.zhixing.core.ownership;

import cn.hutool.core.util.IdUtil;
import com.zhixing.common.BusinessException;
import com.zhixing.common.ErrorCode;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.QaMessageMapper;
import com.zhixing.dao.mapper.QaSessionMapper;
import com.zhixing.dao.mapper.TraceRunMapper;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** 当前用户归属适配器：写路径签发 capability，读路径只返回本人数据。 */
@Component
public class MyBatisUserTurnContexts implements UserTurnContexts, UserContextQueries {

    private final QaSessionMapper sessionMapper;
    private final QaMessageMapper messageMapper;
    private final AgentRunMapper runMapper;
    private final TraceRunMapper traceMapper;

    public MyBatisUserTurnContexts(QaSessionMapper sessionMapper, QaMessageMapper messageMapper,
                                   AgentRunMapper runMapper, TraceRunMapper traceMapper) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.runMapper = runMapper;
        this.traceMapper = traceMapper;
    }

    @Override
    public OwnedSession createSession(String title) {
        long userId = currentUserId();
        QaSession session = new QaSession();
        session.setId(IdUtil.getSnowflakeNextId());
        session.setTitle(title);
        session.setUserId(userId);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        return new OwnedSession(session.getId(), userId);
    }

    @Override
    public OwnedSession requireForAppend(long sessionId) {
        long userId = currentUserId();
        QaSession session = sessionMapper.selectOwnedById(sessionId, userId);
        if (session == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        return new OwnedSession(session.getId(), userId);
    }

    @Override
    public OwnedRun createRun(OwnedSession session, Long kbId, String input) {
        AgentRun run = new AgentRun();
        run.setId(IdUtil.getSnowflakeNextId());
        run.setSessionId(session.id());
        run.setKbId(kbId);
        run.setUserId(session.ownerUserId());
        run.setInput(input);
        run.setStatus("RUNNING");
        run.setIterations(0);
        run.setCreatedAt(LocalDateTime.now());
        run.setUpdatedAt(LocalDateTime.now());
        runMapper.insert(run);
        return new OwnedRun(session, run);
    }

    @Override
    public OwnedRun requireForControl(long runId) {
        long userId = currentUserId();
        AgentRun run = runMapper.selectOwnedById(runId, userId);
        if (run == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return new OwnedRun(new OwnedSession(run.getSessionId(), userId), run);
    }

    @Override
    public List<QaSession> sessions(int limit) {
        return sessionMapper.selectOwnedList(currentUserId(), limit);
    }

    @Override
    public List<QaMessage> messages(long sessionId) {
        OwnedSession session = requireForAppend(sessionId);
        return messageMapper.selectOwnedMessages(session.id(), session.ownerUserId());
    }

    @Override
    public List<AgentRun> runs(Long sessionId) {
        if (sessionId != null) {
            requireForAppend(sessionId);
        }
        return runMapper.selectOwnedList(currentUserId(), sessionId);
    }

    @Override
    public TraceRun trace(long traceId) {
        TraceRun run = traceMapper.selectOwnedById(traceId, currentUserId());
        if (run == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return run;
    }

    @Override
    public List<TraceRun> traces(String bizType, int limit, long offset) {
        return traceMapper.selectOwnedList(currentUserId(), bizType, limit, offset);
    }

    @Override
    public long countTraces(String bizType) {
        return traceMapper.countOwned(currentUserId(), bizType);
    }

    private long currentUserId() {
        return AuthContext.current().id();
    }
}
