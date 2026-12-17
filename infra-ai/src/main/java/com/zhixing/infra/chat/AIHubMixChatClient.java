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
 * AIHubMix 聚合网关对话客户端：标准 OpenAI 兼容端点（多家上游模型经同一网关接入）。
 */
public class AIHubMixChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识。
     */
    public static final String PROVIDER = "aihubmix";

    /**
     * 对话端点（OpenAI 兼容网关标准路径）。
     */
    public static final String DEFAULT_CHAT_PATH = "/v1/chat/completions";

    private final String modelName;

    public AIHubMixChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public AIHubMixChatClient(String baseUrl, String apiKey, String chatPath, String model) {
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
