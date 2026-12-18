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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.zhixing.framework.convention.RetrievedChunk;
import com.zhixing.rag.config.KeywordProperties;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;

/**
 * ES 关键词检索实现（rag.keyword.type=es 条件装配）：按 collection_name 过滤 +
 * content match 检索 topK，命中映射 RetrievedChunk。
 */
@Slf4j
public class EsKeywordRetrieverService implements KeywordRetrieverService {

    private final KeywordProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public EsKeywordRetrieverService(KeywordProperties properties) {
        this.properties = properties;
    }

    @Override
    public List<RetrievedChunk> search(List<String> collectionNames, String query, int topK) {
        if (collectionNames == null || collectionNames.isEmpty() || query == null || query.isBlank() || topK <= 0) {
            return List.of();
        }
        try {
            Map<String, Object> filter = Map.of("terms", Map.of("collection_name", collectionNames));
            Map<String, Object> must = Map.of("match", Map.of("content", query));
            Map<String, Object> bool = Map.of("filter", List.of(filter), "must", List.of(must));
            Map<String, Object> body = Map.of("size", topK, "query", Map.of("bool", bool));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getEs().getUris() + "/" + properties.getEs().getIndex() + "/_search"))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(body)))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("ES HTTP " + response.statusCode());
            }
            JSONObject root = JSONUtil.parseObj(response.body());
            JSONArray hits = root.getJSONObject("hits").getJSONArray("hits");
            List<RetrievedChunk> results = new ArrayList<>();
            for (int i = 0; i < hits.size(); i++) {
                JSONObject hit = hits.getJSONObject(i);
                JSONObject source = hit.getJSONObject("_source");
                results.add(RetrievedChunk.builder()
                        .id(hit.getStr("_id"))
                        .text(source == null ? null : source.getStr("content"))
                        .score(hit.getFloat("_score"))
                        .collectionName(source == null ? null : source.getStr("collection_name"))
                        .docId(source == null ? null : source.getStr("doc_id"))
                        .chunkIndex(source == null ? null : source.getInt("chunk_index"))
                        .build());
            }
            return results;
        } catch (Exception ex) {
            log.warn("ES 关键词检索失败: {}", ex.getMessage());
            return List.of();
        }
    }
}
