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

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.model.EmbeddedChunk;

import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.InsertReq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Milvus 向量写入端（rag.vector.type=milvus 条件装配）：
 * 批量索引/按文档删除/按 id 删除/单分块 upsert（delete+insert）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "milvus")
public class MilvusVectorStoreService implements VectorStoreService {

    private final MilvusClientV2 milvusClient;

    @Override
    public int index(List<Chunk> chunks, List<EmbeddedChunk> embeddedChunks) {
        if (chunks == null || chunks.isEmpty() || embeddedChunks == null
                || chunks.size() != embeddedChunks.size()) {
            return 0;
        }
        String collectionName = chunks.get(0).getMetadata().getCollectionName();
        List<JsonObject> rows = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            rows.add(toRow(chunks.get(i), embeddedChunks.get(i)));
        }
        milvusClient.insert(InsertReq.builder().collectionName(collectionName).data(rows).build());
        return rows.size();
    }

    @Override
    public int upsert(Chunk chunk, EmbeddedChunk embeddedChunk) {
        String collectionName = chunk.getMetadata().getCollectionName();
        milvusClient.delete(DeleteReq.builder().collectionName(collectionName)
                .ids(List.of(chunk.getId())).build());
        milvusClient.insert(InsertReq.builder().collectionName(collectionName)
                .data(List.of(toRow(chunk, embeddedChunk))).build());
        return 1;
    }

    @Override
    public int deleteByDocument(ChunkMetadata metadata) {
        milvusClient.delete(DeleteReq.builder().collectionName(metadata.getCollectionName())
                .filter("doc_id == {doc_id}")
                .filterTemplateValues(java.util.Map.of("doc_id", String.valueOf(metadata.getDocId())))
                .build());
        return 1;
    }

    @Override
    public int deleteByIds(List<String> ids) {
        // Milvus 按 id 删除需 collection 上下文（本接口入参不含集合名），由上层按集合维度删除兜底
        log.warn("Milvus deleteByIds 需集合上下文，已忽略 {} 个 id", ids == null ? 0 : ids.size());
        return 0;
    }

    private JsonObject toRow(Chunk chunk, EmbeddedChunk embeddedChunk) {
        JsonObject row = new JsonObject();
        row.addProperty("id", chunk.getId());
        row.addProperty("content", chunk.getContent());
        row.addProperty("doc_id", chunk.getMetadata().getDocId());
        row.addProperty("chunk_index", chunk.getMetadata().getChunkIndex() == null
                ? 0 : chunk.getMetadata().getChunkIndex());
        JsonArray embedding = new JsonArray();
        if (embeddedChunk != null && embeddedChunk.getEmbedding() != null) {
            for (float value : embeddedChunk.getEmbedding()) {
                embedding.add(value);
            }
        }
        row.add("embedding", embedding);
        return row;
    }
}
