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

import java.io.PrintWriter;
import java.util.Set;

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.errorcode.BaseErrorCode;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 体验环境只读拦截器（endpoints §0.7）：demo-mode 开启后——
 * OPTIONS 与 GET（SSE 路径除外）直接放行；SSE 白名单路径改写 reject 流后关闭；
 * 其余非 GET 写操作以 JSON（A000001）拒绝。开关关闭时全部放行。
 * ASYNC 异步调度（SSE 完成回调）不在业务请求语义内，一律放行。
 */
@Component
@RequiredArgsConstructor
public class DemoModeInterceptor implements HandlerInterceptor {

    /**
     * SSE 白名单路径（context-path 之后的相对路径）。
     */
    public static final Set<String> SSE_PATHS = Set.of("/rag/v3/chat");

    private static final String REJECT_MESSAGE = "体验环境仅支持查询操作";

    private final DemoModeProperties properties;

    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!properties.isDemoMode() || DispatcherType.ASYNC.equals(request.getDispatcherType())) {
            return true;
        }
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        if (HttpMethod.GET.matches(request.getMethod())) {
            if (SSE_PATHS.contains(servletPath(request))) {
                writeSseReject(response);
                return false;
            }
            return true;
        }
        writeJsonReject(response);
        return false;
    }

    private String servletPath(HttpServletRequest request) {
        return request.getRequestURI().substring(request.getContextPath().length());
    }

    private void writeSseReject(HttpServletResponse response) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/event-stream;charset=UTF-8");
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("Connection", "keep-alive");
        PrintWriter writer = response.getWriter();
        writer.write("event: reject\n");
        writer.write("data: {\"type\":\"response\",\"delta\":\"" + REJECT_MESSAGE + "\"}\n\n");
        writer.write("event: done\n");
        writer.write("data: \"[DONE]\"\n\n");
        writer.flush();
    }

    private void writeJsonReject(HttpServletResponse response) throws Exception {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        PrintWriter writer = response.getWriter();
        writer.write(objectMapper.writeValueAsString(new Result<Void>()
                .setCode(BaseErrorCode.CLIENT_ERROR.code()).setMessage(REJECT_MESSAGE)));
        writer.flush();
    }
}
