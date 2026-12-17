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
 * 阿里云百炼（qwen 系）对话客户端：OpenAI 兼容模式端点。
 * 深度思考增量经 reasoning_content 字段下发（qwen3 系 enable_thinking），解析器已覆盖。
 */
public class BaiLianChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "bailian";

    /**
     * OpenAI 兼容模式对话端点（config.md §5.1）。
     */
    public static final String DEFAULT_CHAT_PATH = "/compatible-mode/v1/chat/completions";

    private final String modelName;

    public BaiLianChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public BaiLianChatClient(String baseUrl, String apiKey, String chatPath, String model) {
        super(baseUrl, apiKey, chatPath);
        this.modelName = model;
    }

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（测试打桩 / 路由层统一连接池治理）
     */
    public BaiLianChatClient(String baseUrl, String apiKey, String model, okhttp3.OkHttpClient httpClient) {
        this(baseUrl, apiKey, DEFAULT_CHAT_PATH, model, httpClient);
    }

    public BaiLianChatClient(String baseUrl, String apiKey, String chatPath, String model, okhttp3.OkHttpClient httpClient) {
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
     * 百炼差异：qwen3 系深度思考开关经 {@code enable_thinking} 请求字段下发
     * （compatible-mode 默认关闭，显式 true 后思考增量经 reasoning_content 流式下发）。
     */
    @Override
    protected void customizePayload(com.google.gson.JsonObject payload,
            com.zhixing.framework.convention.ChatRequest request) {
        if (Boolean.TRUE.equals(request.getThinking())) {
            payload.addProperty("enable_thinking", true);
        }
    }
}
