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

package com.zhixing.core.ingest.embed;

import java.util.List;

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.EmbeddedChunk;

/**
 * 分块嵌入服务契约：批量把草稿送嵌入模型产出向量（查询向量另行 L2 归一化），
 * 维度与表列 vector(1536) 绑定。
 */
public interface ChunkEmbeddingService {

    /**
     * 批量嵌入分块（顺序保持，与输入一一对应）。
     */
    List<EmbeddedChunk> embed(List<ChunkDraft> drafts, String collectionName);
}
