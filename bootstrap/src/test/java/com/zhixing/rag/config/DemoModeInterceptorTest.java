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

package com.zhixing.rag.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;

import jakarta.servlet.DispatcherType;

/**
 * 体验环境只读拦截器单元测试：开关关闭全放行 / GET 与 OPTIONS 放行 /
 * SSE 白名单 reject 流 / 写操作 JSON 拒绝（endpoints §0.7 三分支）。
 */
class DemoModeInterceptorTest {

    private final DemoModeProperties properties = new DemoModeProperties();

    private final DemoModeInterceptor interceptor = new DemoModeInterceptor(properties, new ObjectMapper());

    private MockHttpServletRequest request(HttpMethod method, String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(method.name());
        request.setContextPath("/api/zhixing");
        request.setRequestURI("/api/zhixing" + uri);
        return request;
    }

    @Test
    void demoModeOffPassesEverythingThrough() throws Exception {
        properties.setDemoMode(false);

        MockHttpServletResponse writeResponse = new MockHttpServletResponse();
        boolean passed = interceptor.preHandle(request(HttpMethod.POST, "/rag/v3/stop"), writeResponse, null);

        assertThat(passed).isTrue();
        assertThat(writeResponse.getContentAsString()).isEmpty();
    }

    @Test
    void demoModeOnPassesOptionsAndNonSseGet() throws Exception {
        properties.setDemoMode(true);

        assertThat(interceptor.preHandle(request(HttpMethod.OPTIONS, "/users"), new MockHttpServletResponse(), null))
                .isTrue();
        assertThat(interceptor.preHandle(request(HttpMethod.GET, "/user/me"), new MockHttpServletResponse(), null))
                .isTrue();
    }

    @Test
    void demoModeOnRewritesSsePathWithRejectStream() throws Exception {
        properties.setDemoMode(true);

        MockHttpServletRequest request = request(HttpMethod.GET, "/rag/v3/chat");
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean passed = interceptor.preHandle(request, response, null);

        assertThat(passed).isFalse();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).contains("text/event-stream");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-cache");
        assertThat(response.getHeader("Connection")).isEqualTo("keep-alive");
        String body = response.getContentAsString();
        assertThat(body).contains("event: reject");
        assertThat(body).contains("data: {\"type\":\"response\",\"delta\":\"体验环境仅支持查询操作\"}");
        assertThat(body).contains("event: done");
        assertThat(body).contains("data: \"[DONE]\"");
    }

    @Test
    void demoModeOnRejectsWriteOperationsWithJson() throws Exception {
        properties.setDemoMode(true);

        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean passed = interceptor.preHandle(request(HttpMethod.POST, "/rag/v3/stop"), response, null);

        assertThat(passed).isFalse();
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).contains("application/json");
        JsonNode json = new ObjectMapper().readTree(response.getContentAsString());
        assertThat(json.get("code").asText()).isEqualTo("A000001");
        assertThat(json.get("message").asText()).isEqualTo("体验环境仅支持查询操作");
        assertThat(json.get("data").isNull()).isTrue();
    }

    @Test
    void asyncDispatchPassesThroughWhenDemoModeOn() throws Exception {
        properties.setDemoMode(true);

        MockHttpServletRequest request = new MockHttpServletRequest() {
            @Override
            public DispatcherType getDispatcherType() {
                return DispatcherType.ASYNC;
            }
        };
        request.setMethod(HttpMethod.POST.name());
        request.setContextPath("/api/zhixing");
        request.setRequestURI("/api/zhixing/conversations");

        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThat(interceptor.preHandle(request, response, null)).isTrue();
        assertThat(response.getContentAsString()).isEmpty();
    }
}
