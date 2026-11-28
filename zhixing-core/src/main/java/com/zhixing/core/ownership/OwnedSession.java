package com.zhixing.core.ownership;

/** 已通过当前用户归属校验的会话能力。仅 ownership module 可创建。 */
public final class OwnedSession {

    private final long id;

    private final long ownerUserId;

    OwnedSession(long id, long ownerUserId) {
        this.id = id;
        this.ownerUserId = ownerUserId;
    }

    public long id() {
        return id;
    }

    public long ownerUserId() {
        return ownerUserId;
    }
}
