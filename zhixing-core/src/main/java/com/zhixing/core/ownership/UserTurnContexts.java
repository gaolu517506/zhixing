package com.zhixing.core.ownership;

/** 当前用户的会话与运行写入口。所有能力都在副作用前完成归属校验。 */
public interface UserTurnContexts {

    /** 为当前用户创建会话；ADMIN 在用户入口也没有额外权限。 */
    OwnedSession createSession(String title);

    /** 不存在、非本人或历史未归属均返回 Q2001。 */
    OwnedSession requireForAppend(long sessionId);

    /** 创建与 OwnedSession 属主一致的 Agent Run。 */
    OwnedRun createRun(OwnedSession session, Long kbId, String input);

    /** 不存在、非本人、孤儿或 Run/Session 归属冲突均返回 A0004。 */
    OwnedRun requireForControl(long runId);
}
