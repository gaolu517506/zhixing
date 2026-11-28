package com.zhixing.core.memory;

import com.zhixing.core.ownership.OwnedSession;

/** QA 与 Agent 共享的用户私有长期记忆；异步任务显式继承会话属主。 */
public interface PersonalMemory {

    String injectionBlock(OwnedSession session);

    void arbitrateQuietlyAsync(OwnedSession session, String userContent, String assistantContent);
}
