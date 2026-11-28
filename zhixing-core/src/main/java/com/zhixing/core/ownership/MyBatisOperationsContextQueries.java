package com.zhixing.core.ownership;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

import java.util.List;

/** ADMIN-only 非属主查询；调用方负责进一步的敏感字段白名单投影。 */
@Component
public class MyBatisOperationsContextQueries implements OperationsContextQueries {

    private final QaSessionMapper sessionMapper;
    private final QaMessageMapper messageMapper;
    private final AgentRunMapper runMapper;
    private final TraceRunMapper traceMapper;

    public MyBatisOperationsContextQueries(QaSessionMapper sessionMapper, QaMessageMapper messageMapper,
                                           AgentRunMapper runMapper, TraceRunMapper traceMapper) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.runMapper = runMapper;
        this.traceMapper = traceMapper;
    }

    @Override
    public List<QaSession> sessions(int limit) {
        requireAdmin();
        return sessionMapper.selectList(new LambdaQueryWrapper<QaSession>()
                .orderByDesc(QaSession::getId).last("LIMIT " + Math.max(1, Math.min(limit, 100))));
    }

    @Override
    public List<QaMessage> messages(long sessionId) {
        requireAdmin();
        if (sessionMapper.selectById(sessionId) == null) {
            throw new BusinessException(ErrorCode.SESSION_NOT_FOUND);
        }
        return messageMapper.selectList(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, sessionId).orderByAsc(QaMessage::getId));
    }

    @Override
    public AgentRun run(long runId) {
        requireAdmin();
        AgentRun run = runMapper.selectById(runId);
        if (run == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return run;
    }

    @Override
    public List<AgentRun> runs(Long sessionId, int limit) {
        requireAdmin();
        return runMapper.selectList(new LambdaQueryWrapper<AgentRun>()
                .eq(sessionId != null, AgentRun::getSessionId, sessionId)
                .orderByDesc(AgentRun::getId)
                .last("LIMIT " + Math.max(1, Math.min(limit, 100))));
    }

    @Override
    public TraceRun trace(long traceId) {
        requireAdmin();
        TraceRun run = traceMapper.selectById(traceId);
        if (run == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return run;
    }

    @Override
    public List<TraceRun> traces(String bizType, int limit, long offset) {
        requireAdmin();
        return traceMapper.selectList(new LambdaQueryWrapper<TraceRun>()
                .eq(bizType != null && !bizType.isBlank(), TraceRun::getBizType, bizType)
                .orderByDesc(TraceRun::getId)
                .last("LIMIT " + limit + " OFFSET " + offset));
    }

    @Override
    public long countTraces(String bizType) {
        requireAdmin();
        Long count = traceMapper.selectCount(new LambdaQueryWrapper<TraceRun>()
                .eq(bizType != null && !bizType.isBlank(), TraceRun::getBizType, bizType));
        return count == null ? 0 : count;
    }

    private void requireAdmin() {
        if (!AuthContext.current().isAdmin()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }
}
