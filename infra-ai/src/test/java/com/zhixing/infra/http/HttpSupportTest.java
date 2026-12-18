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

import org.junit.jupiter.api.Test;

import com.zhixing.infra.http.ModelClientErrorType;

import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * http 包支撑件断言：URL 规范化拼接、成功断言与错误归因、错误体摘要限长、媒体类型常量。
 */
class HttpSupportTest {

    private static Response responseOf(int code, String body) {
        return new Response.Builder()
                .request(new Request.Builder().url("https://stub.example.com/x").build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(code < 400 ? "OK" : "Error")
                .body(ResponseBody.create(null, body))
                .build();
    }

    @Test
    void urlResolverShouldNormalizeTrailingSlash() {
        assertEquals("https://api.example.com/v1/chat/completions",
                ModelUrlResolver.resolve("https://api.example.com/", "/v1/chat/completions"));
        assertEquals("https://api.example.com/v1/embeddings",
                ModelUrlResolver.resolve("https://api.example.com", "/v1/embeddings"));
    }

    @Test
    void urlResolverShouldFailFastOnBadInput() {
        assertThrows(IllegalArgumentException.class, () -> ModelUrlResolver.resolve(null, "/v1/x"));
        assertThrows(IllegalArgumentException.class, () -> ModelUrlResolver.resolve("  ", "/v1/x"));
        assertThrows(IllegalArgumentException.class, () -> ModelUrlResolver.resolve("https://a.com", "v1/x"));
    }

    @Test
    void ensureSuccessShouldPass2xxAndClassifyNon2xx() throws IOException {
        HttpResponseHelper.ensureSuccess(responseOf(200, "{}"), "bailian");
        HttpResponseHelper.ensureSuccess(responseOf(204, ""), "bailian");

        ModelClientException rateLimited = assertThrows(ModelClientException.class,
                () -> HttpResponseHelper.ensureSuccess(responseOf(429, "{\"e\":\"busy\"}"), "bailian"));
        assertEquals(ModelClientErrorType.RATE_LIMITED, rateLimited.getErrorType());
        assertTrue(rateLimited.getMessage().contains("HTTP 429"));
        assertTrue(rateLimited.getMessage().contains("busy"));

        ModelClientException auth = assertThrows(ModelClientException.class,
                () -> HttpResponseHelper.ensureSuccess(responseOf(401, "{}"), "deepseek"));
        assertEquals(ModelClientErrorType.AUTH_FAILED, auth.getErrorType());

        ModelClientException generic = assertThrows(ModelClientException.class,
                () -> HttpResponseHelper.ensureSuccess(responseOf(500, "{}"), "zhipu"));
        assertEquals(ModelClientErrorType.HTTP_STATUS, generic.getErrorType());
    }

    @Test
    void snippetShouldTruncateAndTolerateNull() {
        assertEquals("", HttpResponseHelper.snippet(null));
        assertEquals("short", HttpResponseHelper.snippet(ResponseBody.create(null, "short")));
        String longBody = "x".repeat(500);
        String snippet = HttpResponseHelper.snippet(ResponseBody.create(null, longBody));
        assertEquals(203, snippet.length(), "200 字符 + 省略号");
        assertTrue(snippet.endsWith("..."));
    }

    @Test
    void mediaTypeConstantsShouldBeShared() {
        assertEquals("application/json; charset=utf-8",
                com.zhixing.infra.http.HttpMediaTypes.APPLICATION_JSON.toString());
        assertEquals("text/event-stream", com.zhixing.infra.http.HttpMediaTypes.EVENT_STREAM.toString());
        assertEquals("Bearer sk-xxx", com.zhixing.infra.http.HttpMediaTypes.bearer("sk-xxx"));
    }

    @Test
    void clientExceptionShouldCarryErrorTypeAndUnifiedErrorCode() {
        ModelClientException exception = new ModelClientException(ModelClientErrorType.NETWORK,
                "连接失败", new IOException("refused"));
        assertEquals(ModelClientErrorType.NETWORK, exception.getErrorType());
        assertTrue(exception.getMessage().contains("连接失败"));
        assertEquals("C000001", exception.errorCode, "统一错误码：调用第三方服务出错");
    }
}
