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
 *
 * <p><b>双轨裁决（类名六家 / 配置四家）</b>：config.md §5.1 ai.providers 仅冻结四家配置段
 * （bailian/siliconflow/deepseek/zhipu），本类<b>无配置段不可路由</b>——无 ai.providers.ollama
 * 键，配置绑定层不会产生本类实例，本类作为「新增供应商扩展机制」的示例保留
 * （structure.md §8 扩展点：配置候选列表出现对应 provider 即可参与路由，零路由代码改动）。</p>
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

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（测试打桩 / 路由层统一连接池治理）
     */
    public OllamaChatClient(String baseUrl, String apiKey, String model, okhttp3.OkHttpClient httpClient) {
        this(baseUrl, apiKey, DEFAULT_CHAT_PATH, model, httpClient);
    }

    public OllamaChatClient(String baseUrl, String apiKey, String chatPath, String model, okhttp3.OkHttpClient httpClient) {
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
