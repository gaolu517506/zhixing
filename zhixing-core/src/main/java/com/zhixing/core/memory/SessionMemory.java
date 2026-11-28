package com.zhixing.core.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.config.MemoryProperties;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.mapper.QaMessageMapper;
import com.zhixing.dao.mapper.QaSessionMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 会话记忆：滚动摘要 + 最近 N 轮完整对话；公开入口只接受已验证归属的会话能力。 */
@Component
public class SessionMemory {

    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";

    private final QaSessionMapper sessionMapper;
    private final QaMessageMapper messageMapper;
    private final MemoryProperties props;

    public SessionMemory(QaSessionMapper sessionMapper, QaMessageMapper messageMapper, MemoryProperties props) {
        this.sessionMapper = sessionMapper;
        this.messageMapper = messageMapper;
        this.props = props;
    }

    /** summary = qa_session.summary_text（可 null）；window = 最近 N 轮完整对话（升序）。 */
    public MemoryView load(OwnedSession session) {
        QaSession persisted = sessionMapper.selectOwnedById(session.id(), session.ownerUserId());
        String summary = persisted == null ? null : persisted.getSummaryText();
        return new MemoryView(summary, slice(session.id()).window());
    }

    /** 已完成的完整轮数 = assistant 消息计数。 */
    public int completedTurns(OwnedSession session) {
        Long count = messageMapper.selectCount(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, session.id())
                .eq(QaMessage::getRole, ROLE_ASSISTANT));
        return count == null ? 0 : count.intValue();
    }

    /** 窗口之外的更早完整轮次（升序）。 */
    public List<Turn> turnsBeforeWindow(OwnedSession session) {
        Long boundaryId = slice(session.id()).boundaryId();
        if (boundaryId == null) {
            return List.of();
        }
        List<QaMessage> earlier = messageMapper.selectList(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, session.id())
                .lt(QaMessage::getId, boundaryId)
                .orderByAsc(QaMessage::getId));
        return pairAll(earlier);
    }

    /** 摘要只能写回同一属主的会话，避免 capability 获取后发生归属变化造成错写。 */
    public void saveSummary(OwnedSession session, long summarizedMsgId, String summary) {
        sessionMapper.updateOwnedSummary(session.id(), session.ownerUserId(), summary, summarizedMsgId);
    }

    private record Slice(Long boundaryId, List<Turn> window) {
    }

    /** 尾部 2N+1 条足以判定窗口，尾部 user 半轮不进入 window。 */
    private Slice slice(long sessionId) {
        int n = props.getWindowSize();
        List<QaMessage> tail = messageMapper.selectList(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, sessionId)
                .orderByDesc(QaMessage::getId)
                .last("LIMIT " + (2L * n + 1)));
        List<QaMessage> asc = new ArrayList<>(tail);
        Collections.reverse(asc);

        List<Turn> window = new ArrayList<>();
        Long boundaryId = null;
        int i = asc.size() - 1;
        if (i >= 0 && isUser(asc.get(i))) {
            i--;
        }
        while (i >= 1 && window.size() < n * 2) {
            QaMessage assistant = asc.get(i);
            QaMessage user = asc.get(i - 1);
            if (!isAssistant(assistant) || !isUser(user)) {
                break;
            }
            window.add(0, new Turn(ROLE_ASSISTANT, assistant.getContent()));
            window.add(0, new Turn(ROLE_USER, user.getContent()));
            boundaryId = user.getId();
            i -= 2;
        }
        return new Slice(boundaryId, List.copyOf(window));
    }

    private static List<Turn> pairAll(List<QaMessage> msgs) {
        List<Turn> turns = new ArrayList<>();
        for (int i = 0; i + 1 < msgs.size(); i += 2) {
            if (!isUser(msgs.get(i)) || !isAssistant(msgs.get(i + 1))) {
                break;
            }
            turns.add(new Turn(ROLE_USER, msgs.get(i).getContent()));
            turns.add(new Turn(ROLE_ASSISTANT, msgs.get(i + 1).getContent()));
        }
        return List.copyOf(turns);
    }

    private static boolean isUser(QaMessage m) {
        return ROLE_USER.equals(m.getRole());
    }

    private static boolean isAssistant(QaMessage m) {
        return ROLE_ASSISTANT.equals(m.getRole());
    }
}
