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
import java.util.Comparator;
import java.util.List;

import com.zhixing.framework.convention.RetrievedChunk;

import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.response.SearchResp;

import lombok.RequiredArgsConstructor;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * Milvus 向量检索端（rag.vector.type=milvus 条件装配）：逐集合 ANN 检索后
 * 按 score 降序合并取总 topK（COSINE 度量下 score 即余弦相似度）。
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "milvus")
public class MilvusVectorRetrieverService implements VectorRetrieverService {

    private final MilvusClientV2 milvusClient;

    @Override
    public List<RetrievedChunk> retrieve(List<String> collectionNames, float[] queryVector, int topK) {
        if (collectionNames == null || collectionNames.isEmpty() || queryVector == null || topK <= 0) {
            return List.of();
        }
        List<RetrievedChunk> merged = new ArrayList<>();
        for (String collectionName : collectionNames) {
            SearchResp resp = milvusClient.search(SearchReq.builder()
                    .collectionName(collectionName)
                    .annsField("embedding")
                    .data(List.of(new FloatVec(queryVector)))
                    .topK(topK)
                    .outputFields(List.of("content", "doc_id", "chunk_index"))
                    .build());
            List<List<SearchResp.SearchResult>> results = resp.getSearchResults();
            if (results == null || results.isEmpty()) {
                continue;
            }
            for (SearchResp.SearchResult result : results.get(0)) {
                merged.add(toChunk(result, collectionName));
            }
        }
        return merged.stream()
                .sorted(Comparator.comparing((RetrievedChunk chunk) -> chunk.getScore() == null
                        ? Float.MIN_VALUE : chunk.getScore()).reversed())
                .limit(topK)
                .toList();
    }

    private RetrievedChunk toChunk(SearchResp.SearchResult result, String collectionName) {
        java.util.Map<String, Object> entity = result.getEntity() == null
                ? java.util.Map.of() : result.getEntity();
        return RetrievedChunk.builder()
                .id(result.getId() == null ? null : String.valueOf(result.getId()))
                .text(entity.get("content") == null ? null : String.valueOf(entity.get("content")))
                .score(result.getScore())
                .collectionName(collectionName)
                .docId(entity.get("doc_id") == null ? null : String.valueOf(entity.get("doc_id")))
                .chunkIndex(entity.get("chunk_index") == null ? null
                        : Integer.valueOf(String.valueOf(entity.get("chunk_index"))))
                .build();
    }
}
