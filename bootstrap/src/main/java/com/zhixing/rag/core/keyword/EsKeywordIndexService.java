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

package com.zhixing.rag.core.keyword;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.rag.config.KeywordProperties;

import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * ES 关键词索引写入实现（rag.keyword.type=es 条件装配）：全库共享索引
 * zhixing_keyword_store，按 collection_name 字段区分知识库；JDK HttpClient 直连 ES REST。
 */
@Slf4j
public class EsKeywordIndexService implements KeywordIndexService {

    private final KeywordProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public EsKeywordIndexService(KeywordProperties properties) {
        this.properties = properties;
    }

    @Override
    public int index(List<Chunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return 0;
        }
        int indexed = 0;
        for (Chunk chunk : chunks) {
            try {
                java.util.Map<String, Object> body = new java.util.LinkedHashMap<>();
                body.put("content", chunk.getContent());
                body.put("collection_name", chunk.getMetadata().getCollectionName());
                body.put("doc_id", chunk.getMetadata().getDocId());
                body.put("chunk_index", chunk.getMetadata().getChunkIndex());
                send("PUT", "/" + properties.getEs().getIndex() + "/_doc/" + chunk.getId() + "?refresh=true",
                        JSONUtil.toJsonStr(body));
                indexed++;
            } catch (Exception ex) {
                log.warn("ES 关键词索引写入失败（不阻断主链路）: {}", ex.getMessage());
            }
        }
        return indexed;
    }

    @Override
    public void deleteByDocument(String collectionName, String docId) {
        java.util.Map<String, Object> termDoc = java.util.Map.of("term", java.util.Map.of("doc_id", docId));
        java.util.Map<String, Object> termCol = java.util.Map.of("term",
                java.util.Map.of("collection_name", collectionName));
        String body = JSONUtil.toJsonStr(java.util.Map.of("query",
                java.util.Map.of("bool", java.util.Map.of("must", List.of(termDoc, termCol)))));
        try {
            send("POST", "/" + properties.getEs().getIndex() + "/_delete_by_query", body);
        } catch (Exception ex) {
            log.warn("ES 按文档清理失败（不阻断主链路）: {}", ex.getMessage());
        }
    }

    @Override
    public void deleteByCollection(String collectionName) {
        String body = JSONUtil.toJsonStr(java.util.Map.of("query",
                java.util.Map.of("term", java.util.Map.of("collection_name", collectionName))));
        try {
            send("POST", "/" + properties.getEs().getIndex() + "/_delete_by_query", body);
        } catch (Exception ex) {
            log.warn("ES 按集合清理失败（不阻断主链路）: {}", ex.getMessage());
        }
    }

    private void send(String method, String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(properties.getEs().getUris() + path))
                .header("Content-Type", "application/json")
                .method(method, HttpRequest.BodyPublishers.ofString(json))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("ES HTTP " + response.statusCode());
        }
    }
}
