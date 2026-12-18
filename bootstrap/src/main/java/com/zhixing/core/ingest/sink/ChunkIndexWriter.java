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

package com.zhixing.core.ingest.sink;

import java.util.List;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkMetadata;

/**
 * 向量索引写入契约：嵌入分块写入向量库（pgvector 共享表），
 * 按文档维度提供先清后写语义。
 */
public interface ChunkIndexWriter {

    /**
     * 索引写入（批量）。
     *
     * @return 索引条数
     */
    int index(List<Chunk> chunks, List<com.zhixing.core.chunk.model.EmbeddedChunk> embeddedChunks);

    /**
     * 按文档清旧向量（重分块前置步骤）。
     */
    int deleteByDocument(ChunkMetadata metadata);
}
