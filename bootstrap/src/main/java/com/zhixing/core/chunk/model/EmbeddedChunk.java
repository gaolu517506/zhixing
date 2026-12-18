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
 * 嵌入后分块：草稿 + 嵌入向量（写入向量库的完整载荷）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EmbeddedChunk {

    /** 分块草稿 */
    private ChunkDraft draft;

    /** 嵌入向量（维度与集合模型绑定，如 1536） */
    private float[] embedding;
}
