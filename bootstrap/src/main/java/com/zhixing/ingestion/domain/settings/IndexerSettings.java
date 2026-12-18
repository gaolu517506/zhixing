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

package com.zhixing.ingestion.domain.settings;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Indexer 节点配置（附录 D：embeddingModel + includeEnhancedContent + metadataFields）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IndexerSettings {

    /** 嵌入模型候选 ID（如 qwen-emb-8b） */
    private String embeddingModel;

    /** 是否用增强后内容生成嵌入文本 */
    private Boolean includeEnhancedContent;

    /** 注入向量 metadata 的字段名列表（从任务 metadata 取值） */
    @Builder.Default
    private List<String> metadataFields = new ArrayList<>();
}
