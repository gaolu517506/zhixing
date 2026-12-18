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
 * 智谱（glm 系）对话客户端：OpenAI 兼容端点。
 * glm-4.7 深度思考模式增量经 reasoning_content 字段下发，解析器已覆盖。
 */
public class ZhipuChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "zhipu";

    /**
     * 对话端点（config.md §5.1）。
     */
    public static final String DEFAULT_CHAT_PATH = "/api/paas/v4/chat/completions";

    private final String modelName;

    public ZhipuChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public ZhipuChatClient(String baseUrl, String apiKey, String chatPath, String model) {
        super(baseUrl, apiKey, chatPath);
        this.modelName = model;
    }

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（测试打桩 / 路由层统一连接池治理）
     */
    public ZhipuChatClient(String baseUrl, String apiKey, String model, okhttp3.OkHttpClient httpClient) {
        this(baseUrl, apiKey, DEFAULT_CHAT_PATH, model, httpClient);
    }

    public ZhipuChatClient(String baseUrl, String apiKey, String chatPath, String model, okhttp3.OkHttpClient httpClient) {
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
     * 智谱差异：思考开关经 {@code thinking: {"type": enabled|disabled}} 请求对象下发
     * （glm-4.x 语义，Boolean 显式 true/false 均映射，null 不下发走供应商默认）。
     */
    @Override
    protected void customizePayload(com.google.gson.JsonObject payload,
            com.zhixing.framework.convention.ChatRequest request) {
        Boolean thinking = request.getThinking();
        if (thinking != null) {
            com.google.gson.JsonObject thinkingNode = new com.google.gson.JsonObject();
            thinkingNode.addProperty("type", thinking ? "enabled" : "disabled");
            payload.add("thinking", thinkingNode);
        }
    }
}
