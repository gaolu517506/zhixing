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

package com.zhixing.infra.chat;

/**
 * SiliconFlow 对话客户端：标准 OpenAI 兼容端点。
 */
public class SiliconFlowChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "siliconflow";

    /**
     * 对话端点（config.md §5.1）。
     */
    public static final String DEFAULT_CHAT_PATH = "/v1/chat/completions";

    private final String modelName;

    public SiliconFlowChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public SiliconFlowChatClient(String baseUrl, String apiKey, String chatPath, String model) {
        super(baseUrl, apiKey, chatPath);
        this.modelName = model;
    }

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（测试打桩 / 路由层统一连接池治理）
     */
    public SiliconFlowChatClient(String baseUrl, String apiKey, String model, okhttp3.OkHttpClient httpClient) {
        this(baseUrl, apiKey, DEFAULT_CHAT_PATH, model, httpClient);
    }

    public SiliconFlowChatClient(String baseUrl, String apiKey, String chatPath, String model, okhttp3.OkHttpClient httpClient) {
        super(baseUrl, apiKey, chatPath, httpClient);
        this.modelName = model;
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public String model() {
        return modelName;
    }

    /**
     * SiliconFlow 差异：思考开关经 {@code enable_thinking} 请求字段下发（Qwen3 系思考模型）；
     * 采样参数比 OpenAI 基座多支持 {@code top_k}。
     */
    @Override
    protected void customizePayload(com.google.gson.JsonObject payload,
            com.zhixing.framework.convention.ChatRequest request) {
        if (Boolean.TRUE.equals(request.getThinking())) {
            payload.addProperty("enable_thinking", true);
        }
        if (request.getTopK() != null) {
            payload.addProperty("top_k", request.getTopK());
        }
    }
}
