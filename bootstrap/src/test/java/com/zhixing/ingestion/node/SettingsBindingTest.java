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

package com.zhixing.ingestion.node;

import java.util.Map;

import com.zhixing.ingestion.domain.enums.EnhanceType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;

import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 节点 settings JSON Map 绑定矩阵：附录 D 契约值（fetch/parser/enhancer/chunker/indexer）
 * 到强类型 settings 的转换（枚举下划线值大小写不敏感绑定）。
 */
class SettingsBindingTest {

    @Test
    @DisplayName("enhancer settings：context_enhance 绑定为 EnhanceType.CONTEXT_ENHANCE + 提示词字段")
    void enhancerSettingsBinding() {
        Map<String, Object> settings = JSONUtil.parseObj("""
                {"modelId":"qwen-plus","tasks":[{"type":"context_enhance","systemPrompt":"sys","userPromptTemplate":"请整理：{{text}}"}]}
                """);
        NodeConfig config = NodeConfig.builder().nodeId("enhancer-1").settings(settings).build();
        var bound = JSONUtil.toBean(JSONUtil.toJsonStr(config.getSettings()),
                com.zhixing.ingestion.domain.settings.EnhancerSettings.class);
        assertThat(bound.getModelId()).isEqualTo("qwen-plus");
        assertThat(bound.getTasks()).hasSize(1);
        assertThat(bound.getTasks().get(0).getType()).isEqualTo(EnhanceType.CONTEXT_ENHANCE);
        assertThat(bound.getTasks().get(0).getUserPromptTemplate()).contains("{{text}}");
    }

    @Test
    @DisplayName("chunker settings：fixed_size + chunkSize/overlapSize 契约值绑定")
    void chunkerSettingsBinding() {
        Map<String, Object> settings = JSONUtil.parseObj("""
                {"strategy":"fixed_size","chunkSize":512,"overlapSize":128}
                """);
        var bound = JSONUtil.toBean(JSONUtil.toJsonStr(settings),
                com.zhixing.ingestion.domain.settings.ChunkerSettings.class);
        assertThat(bound.getStrategy()).isEqualTo("fixed_size");
        assertThat(bound.getChunkSize()).isEqualTo(512);
        assertThat(bound.getOverlapSize()).isEqualTo(128);
    }

    @Test
    @DisplayName("indexer settings：embeddingModel/includeEnhancedContent/metadataFields 绑定")
    void indexerSettingsBinding() {
        Map<String, Object> settings = JSONUtil.parseObj("""
                {"embeddingModel":"qwen-emb-8b","includeEnhancedContent":true,"metadataFields":["category","department"]}
                """);
        var bound = JSONUtil.toBean(JSONUtil.toJsonStr(settings),
                com.zhixing.ingestion.domain.settings.IndexerSettings.class);
        assertThat(bound.getEmbeddingModel()).isEqualTo("qwen-emb-8b");
        assertThat(bound.getIncludeEnhancedContent()).isTrue();
        assertThat(bound.getMetadataFields()).containsExactly("category", "department");
    }
}
