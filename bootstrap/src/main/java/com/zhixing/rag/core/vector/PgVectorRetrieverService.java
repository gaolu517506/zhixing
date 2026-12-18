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
import java.util.stream.Collectors;

import com.zhixing.framework.convention.RetrievedChunk;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * pgvector 检索端（schema.md §4 契约）：
 * 查询向量先 L2 归一化（1 - 余弦距离 = 余弦相似度，score 直接可用）；
 * 会话级调参 SET LOCAL hnsw.ef_search = 200 + SET LOCAL hnsw.iterative_scan = relaxed_order
 * （事务内同一连接生效）；相似度检索 SQL 按契约形状：
 * 1 - (embedding &lt;=&gt; ?::vector) AS score WHERE collection_name = ANY(?::text[])
 * ORDER BY embedding &lt;=&gt; ?::vector LIMIT ?（集合多值过滤参数化数组等价改写 IN (?, ...)）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "pg", matchIfMissing = true)
public class PgVectorRetrieverService implements VectorRetrieverService {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    @Override
    public List<RetrievedChunk> retrieve(List<String> collectionNames, float[] queryVector, int topK) {
        if (collectionNames == null || collectionNames.isEmpty() || queryVector == null || topK <= 0) {
            return List.of();
        }
        float[] normalized = l2Normalize(queryVector);
        String literal = PgVectorStoreService.toVectorLiteral(normalized);
        String arrayLiteral = toTextArrayLiteral(collectionNames);
        List<RetrievedChunk> rows = transactionTemplate.execute(status -> {
            jdbcTemplate.execute("SET LOCAL hnsw.ef_search = 200");
            jdbcTemplate.execute("SET LOCAL hnsw.iterative_scan = relaxed_order");
            return jdbcTemplate.query(
                    "SELECT id, content, collection_name, 1 - (embedding <=> ?::vector) AS score "
                            + "FROM t_knowledge_vector WHERE collection_name = ANY(?::text[]) "
                            + "ORDER BY embedding <=> ?::vector LIMIT ?",
                    (rs, rowNum) -> RetrievedChunk.builder()
                            .id(rs.getString("id"))
                            .text(rs.getString("content"))
                            .collectionName(rs.getString("collection_name"))
                            .score(rs.getFloat("score"))
                            .build(),
                    literal, arrayLiteral, literal, topK);
        });
        return rows == null ? List.of() : rows;
    }

    /**
     * 集合名列表转 PostgreSQL text[] 字面量 {"a","b"}（转义内嵌双引号与反斜杠）。
     */
    static String toTextArrayLiteral(List<String> collectionNames) {
        return collectionNames.stream()
                .map(name -> "\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"")
                .collect(Collectors.joining(",", "{", "}"));
    }

    /**
     * 查询向量 L2 归一化为单位向量（零向量原样返回）。
     */
    static float[] l2Normalize(float[] vector) {
        double sum = 0;
        for (float value : vector) {
            sum += value * value;
        }
        double norm = Math.sqrt(sum);
        if (norm == 0 || Double.isNaN(norm)) {
            return vector;
        }
        float[] normalized = new float[vector.length];
        for (int i = 0; i < vector.length; i++) {
            normalized[i] = (float) (vector[i] / norm);
        }
        return normalized;
    }
}
