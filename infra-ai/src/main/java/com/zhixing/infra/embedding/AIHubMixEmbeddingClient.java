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

package com.zhixing.infra.embedding;

/**
 * AIHubMix 聚合网关嵌入客户端：标准 OpenAI 兼容端点。
 *
 * <p><b>双轨裁决（类名/配置）</b>：ai.embedding.candidates 仅冻结 siliconflow 与 bailian
 * 两家（config.md §5.5），本类<b>无配置段不可路由</b>，作为「新增嵌入供应商扩展机制」示例保留。</p>
 */
public class AIHubMixEmbeddingClient extends AbstractOpenAIStyleEmbeddingClient {

    /**
     * 供应商标识。
     */
    public static final String PROVIDER = "aihubmix";

    /**
     * 嵌入端点（OpenAI 兼容网关标准路径）。
     */
    public static final String DEFAULT_EMBEDDINGS_PATH = "/v1/embeddings";

    public AIHubMixEmbeddingClient(String baseUrl, String apiKey, String model, int dimension) {
        super(baseUrl, apiKey, DEFAULT_EMBEDDINGS_PATH, model, dimension);
    }

    public AIHubMixEmbeddingClient(String baseUrl, String apiKey, String embeddingsPath, String model,
            int dimension) {
        super(baseUrl, apiKey, embeddingsPath, model, dimension);
    }

    @Override
    public String provider() {
        return PROVIDER;
    }
}
