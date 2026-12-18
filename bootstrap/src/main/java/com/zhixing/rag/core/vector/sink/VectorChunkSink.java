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

package com.zhixing.rag.core.vector.sink;

import java.util.List;

import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.ingest.sink.ChunkIndexWriter;
import com.zhixing.rag.core.vector.VectorStoreService;

import lombok.RequiredArgsConstructor;

/**
 * 向量分块 sink 适配：把摄取内核的分块索引写入委托给当前向量后端（PostgreSQL / Milvus）。
 */
@RequiredArgsConstructor
public class VectorChunkSink implements ChunkIndexWriter {

    private final VectorStoreService vectorStoreService;

    @Override
    public int index(List<Chunk> chunks, List<EmbeddedChunk> embeddedChunks) {
        return vectorStoreService.index(chunks, embeddedChunks);
    }

    @Override
    public int deleteByDocument(com.zhixing.core.chunk.model.ChunkMetadata metadata) {
        return vectorStoreService.deleteByDocument(metadata);
    }
}
