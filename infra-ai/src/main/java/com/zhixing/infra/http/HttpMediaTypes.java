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

package com.zhixing.infra.http;

import okhttp3.MediaType;

/**
 * 模型客户端 HTTP 常量集中定义：媒体类型与鉴权头（各客户端统一引用，消除字面量散落）。
 */
public final class HttpMediaTypes {

    /**
     * JSON 请求体媒体类型。
     */
    public static final MediaType APPLICATION_JSON = MediaType.parse("application/json; charset=utf-8");

    /**
     * SSE 流式响应媒体类型。
     */
    public static final MediaType EVENT_STREAM = MediaType.parse("text/event-stream");

    /**
     * 鉴权头名。
     */
    public static final String AUTHORIZATION = "Authorization";

    /**
     * Bearer 鉴权前缀。
     */
    public static final String BEARER_PREFIX = "Bearer ";

    /**
     * 期望响应类型头名（SSE 流式请求携带）。
     */
    public static final String ACCEPT = "Accept";

    private HttpMediaTypes() {
    }

    /**
     * 构造 Bearer 鉴权头值。
     */
    public static String bearer(String apiKey) {
        return BEARER_PREFIX + apiKey;
    }
}
