package com.zhixing.core.ownership;

import com.zhixing.dao.entity.AgentRun;

/** 已验证 Run 与所属会话归属一致的控制能力。仅 ownership module 可创建。 */
public final class OwnedRun {

    private final OwnedSession session;

    private final AgentRun snapshot;

    OwnedRun(OwnedSession session, AgentRun snapshot) {
        this.session = session;
        this.snapshot = snapshot;
    }

    public long id() {
        return snapshot.getId();
    }

    public OwnedSession session() {
        return session;
    }

    public long ownerUserId() {
        return session.ownerUserId();
    }

    public Long kbId() {
        return snapshot.getKbId();
    }

    public String status() {
        return snapshot.getStatus();
    }

    public String input() {
        return snapshot.getInput();
    }

    public int iterations() {
        return snapshot.getIterations() == null ? 0 : snapshot.getIterations();
    }

    public String messagesSnapshot() {
        return snapshot.getMessagesSnapshot();
    }

    public String pendingTool() {
        return snapshot.getPendingTool();
    }
}
