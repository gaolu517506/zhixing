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

package com.zhixing.user.config;

import org.springframework.http.HttpMethod;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Sa-Token 拦截器链放行规则（endpoints §0.6）：业务白名单与两类放行请求
 * （ASYNC 异步调度 / OPTIONS 预检）。三段链的注册由 rag 车道例外
 * {@code com.zhixing.rag.config.WebConfig} 统一装配，本类只承载规则本体。
 */
public final class SaTokenConfig {

    /**
     * 鉴权白名单：登录端点与错误页。
     */
    public static final String[] EXCLUDE_PATH_PATTERNS = {"/auth/**", "/error"};

    private SaTokenConfig() {
    }

    /**
     * ASYNC 异步调度（SSE 完成回调）与 OPTIONS 预检不进入拦截语义。
     */
    public static boolean shouldSkip(HttpServletRequest request) {
        return DispatcherType.ASYNC.equals(request.getDispatcherType())
                || HttpMethod.OPTIONS.matches(request.getMethod());
    }
}
