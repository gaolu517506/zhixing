package com.zhixing.core.ownership;

import com.zhixing.dao.entity.AgentRun;

/** 测试专用 capability 工厂；生产代码仍只能经 ownership module 取得 Owned 类型。 */
public final class OwnedTestFixtures {

    private OwnedTestFixtures() {
    }

    public static OwnedSession session(long id, long ownerUserId) {
        return new OwnedSession(id, ownerUserId);
    }

    public static OwnedRun run(OwnedSession session, AgentRun snapshot) {
        return new OwnedRun(session, snapshot);
    }
}
