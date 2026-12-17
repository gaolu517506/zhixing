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

package com.zhixing.core.chunk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分块草稿：blockaware 分块产出（嵌入前的中间态），
 * content 为落库内容，embeddingText 为实际送入嵌入模型的向量文本（默认同 content）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkDraft {

    /** 分块内容 */
    private String content;

    /** 向量文本（与 content 不同时才显式设置，如表格摘要增强） */
    private String embeddingText;

    /** 元数据 */
    private ChunkMetadata metadata;

    /**
     * 取送嵌入的文本（缺省回 content）。
     */
    public String textForEmbedding() {
        return embeddingText == null || embeddingText.isBlank() ? content : embeddingText;
    }
}
