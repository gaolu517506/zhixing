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

import java.io.IOException;

import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 模型客户端 HTTP 响应辅助：成功断言（非 2xx 抛 {@link ModelClientException} 并附错误体摘要）、
 * 错误体安全读取（限长防超大错误页刷屏）。
 */
public final class HttpResponseHelper {

    /**
     * 错误响应体进异常消息的最大长度。
     */
    private static final int SNIPPET_LIMIT = 200;

    private HttpResponseHelper() {
    }

    /**
     * 成功断言：非 2xx 抛按状态归因的 {@link ModelClientException}（消息含状态码与错误体摘要）。
     */
    public static void ensureSuccess(Response response, String providerLabel) throws IOException {
        if (response.isSuccessful()) {
            return;
        }
        throw new ModelClientException(ModelClientErrorType.fromHttpStatus(response.code()),
                providerLabel + " HTTP " + response.code() + ": " + snippet(response.body()));
    }

    /**
     * 错误体摘要安全读取（IO 失败降级空串，限长截断）。
     */
    public static String snippet(ResponseBody body) {
        if (body == null) {
            return "";
        }
        try {
            String text = body.string();
            return text.length() <= SNIPPET_LIMIT ? text : text.substring(0, SNIPPET_LIMIT) + "...";
        } catch (IOException e) {
            return "";
        }
    }
}
