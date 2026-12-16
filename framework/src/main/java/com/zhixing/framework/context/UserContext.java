/*
 * Copyright 2026 the zhixing authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhixing.framework.context;

import com.alibaba.ttl.TransmittableThreadLocal;
import com.zhixing.framework.exception.ClientException;

/**
 * 用户上下文容器：基于 {@link TransmittableThreadLocal} 的线程级登录态容器，
 * TTL 保证线程池透传。
 */
public final class UserContext {

    private static final TransmittableThreadLocal<LoginUser> CONTEXT = new TransmittableThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser user) {
        CONTEXT.set(user);
    }

    public static LoginUser get() {
        return CONTEXT.get();
    }

    public static LoginUser requireUser() {
        LoginUser user = get();
        if (user == null) {
            throw new ClientException("未获取到当前登录用户");
        }
        return user;
    }

    public static String getUserId() {
        LoginUser user = get();
        return user == null ? null : user.getUserId();
    }

    public static String getUsername() {
        LoginUser user = get();
        return user == null ? null : user.getUsername();
    }

    public static String getRole() {
        LoginUser user = get();
        return user == null ? null : user.getRole();
    }

    public static String getAvatar() {
        LoginUser user = get();
        return user == null ? null : user.getAvatar();
    }

    public static void clear() {
        CONTEXT.remove();
    }

    public static boolean hasUser() {
        return get() != null;
    }
}
