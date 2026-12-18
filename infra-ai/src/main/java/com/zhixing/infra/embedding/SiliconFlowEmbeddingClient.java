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
 * SiliconFlow 嵌入客户端：标准 OpenAI 兼容端点（默认候选 qwen-emb-8b 的供应商，
 * config.md §5.5 priority 1）。
 */
public class SiliconFlowEmbeddingClient extends AbstractOpenAIStyleEmbeddingClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "siliconflow";

    /**
     * 嵌入端点（config.md §5.1）。
     */
    public static final String DEFAULT_EMBEDDINGS_PATH = "/v1/embeddings";

    public SiliconFlowEmbeddingClient(String baseUrl, String apiKey, String model, int dimension) {
        super(baseUrl, apiKey, DEFAULT_EMBEDDINGS_PATH, model, dimension);
    }

    public SiliconFlowEmbeddingClient(String baseUrl, String apiKey, String embeddingsPath, String model,
            int dimension) {
        super(baseUrl, apiKey, embeddingsPath, model, dimension);
    }

    @Override
    public String provider() {
        return PROVIDER;
    }
}
