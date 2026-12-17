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
 * DeepSeek 对话客户端：标准 OpenAI 兼容端点。
 * deepseek-reasoner 深度思考增量经 reasoning_content 字段下发，解析器已覆盖。
 *
 * <p>无私有差异钩子：深度思考为模型级路由（deepseek-chat / deepseek-reasoner 两个候选模型，
 * reasoner 自动深思），无请求体开关参数——{@code thinking} 占坑字段在此供应商不下发，模型选择即开关。</p>
 */
public class DeepSeekChatClient extends AbstractOpenAIStyleChatClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "deepseek";

    /**
     * 对话端点（config.md §5.1）。
     */
    public static final String DEFAULT_CHAT_PATH = "/chat/completions";

    private final String modelName;

    public DeepSeekChatClient(String baseUrl, String apiKey, String model) {
        super(baseUrl, apiKey, DEFAULT_CHAT_PATH);
        this.modelName = model;
    }

    public DeepSeekChatClient(String baseUrl, String apiKey, String chatPath, String model) {
        super(baseUrl, apiKey, chatPath);
        this.modelName = model;
    }

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（测试打桩 / 路由层统一连接池治理）
     */
    public DeepSeekChatClient(String baseUrl, String apiKey, String model, okhttp3.OkHttpClient httpClient) {
        this(baseUrl, apiKey, DEFAULT_CHAT_PATH, model, httpClient);
    }

    public DeepSeekChatClient(String baseUrl, String apiKey, String chatPath, String model, okhttp3.OkHttpClient httpClient) {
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
}
