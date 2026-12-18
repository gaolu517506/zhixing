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

package com.zhixing.rag.core.vector.decorator;

import java.util.List;
import java.util.function.BiConsumer;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.rag.core.vector.VectorStoreService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 向量写入的「关键词索引同步」装饰器：委托底层向量服务后，把同一批分块
 * 经同步钩子写入关键词索引（rag.keyword.type=es 时装配；钩子失败不阻断向量写入）。
 */
@Slf4j
@RequiredArgsConstructor
public class KeywordSyncingVectorStoreService implements VectorStoreService {

    private final VectorStoreService delegate;
    private final BiConsumer<List<Chunk>, List<EmbeddedChunk>> keywordSyncHook;

    @Override
    public int index(List<Chunk> chunks, List<EmbeddedChunk> embeddedChunks) {
        int count = delegate.index(chunks, embeddedChunks);
        if (keywordSyncHook != null) {
            try {
                keywordSyncHook.accept(chunks, embeddedChunks);
            } catch (Exception ex) {
                log.warn("关键词索引同步失败（不阻断向量写入）: {}", ex.getMessage());
            }
        }
        return count;
    }

    @Override
    public int upsert(Chunk chunk, EmbeddedChunk embeddedChunk) {
        int count = delegate.upsert(chunk, embeddedChunk);
        if (keywordSyncHook != null) {
            try {
                keywordSyncHook.accept(List.of(chunk), List.of(embeddedChunk));
            } catch (Exception ex) {
                log.warn("关键词索引同步失败（不阻断向量 upsert）: {}", ex.getMessage());
            }
        }
        return count;
    }

    @Override
    public int deleteByDocument(ChunkMetadata metadata) {
        return delegate.deleteByDocument(metadata);
    }

    @Override
    public int deleteByIds(List<String> ids) {
        return delegate.deleteByIds(ids);
    }
}
