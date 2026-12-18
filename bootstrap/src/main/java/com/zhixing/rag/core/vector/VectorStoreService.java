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

package com.zhixing.rag.core.vector;

import java.util.List;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.core.ingest.sink.ChunkIndexWriter;

/**
 * 向量写入服务契约：在 ChunkIndexWriter 批量索引/按文档清旧之上，
 * 补单分块 upsert 与按 id 批量删除（schema.md §4）。
 */
public interface VectorStoreService extends ChunkIndexWriter {

    /**
     * 单分块 upsert（同 id 覆盖）。
     */
    int upsert(Chunk chunk, EmbeddedChunk embeddedChunk);

    /**
     * 按 id 批量删除。
     */
    int deleteByIds(List<String> ids);
}
