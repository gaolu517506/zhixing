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
 * Ollama 本地推理对话客户端：OpenAI 兼容端点（本地部署无鉴权，apiKey 空白时模板基类
 * 不携带 Authorization 头）。
 */
public class OllamaChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识。
     */
    public static final String PROVIDER = "ollama";

    /**
     * 对话端点（Ollama OpenAI 兼容层标准路径）。
     */
    public static final String DEFAULT_CHAT_PATH = "/v1/chat/completions";

    private final String modelName;

    public OllamaChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public OllamaChatClient(String baseUrl, String apiKey, String chatPath, String model) {
        super(baseUrl, apiKey, chatPath);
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
}
