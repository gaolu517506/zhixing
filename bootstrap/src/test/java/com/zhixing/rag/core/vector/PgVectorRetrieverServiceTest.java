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

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zhixing.framework.convention.RetrievedChunk;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * pgvector 检索端真实库测试（zhixing-pg-t9，5433）：相似度 SQL 语义 + L2 归一化
 * （未归一化查询向量也能得到余弦相似度）+ 集合过滤 + topK 限制。
 */
class PgVectorRetrieverServiceTest {

    private static final String COLLECTION = "st6-retrieve-collection";
    private static final int DIM = 1536;

    private static HikariDataSource dataSource;
    private static JdbcTemplate jdbcTemplate;
    private static PgVectorRetrieverService service;

    @BeforeAll
    static void setUp() {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:postgresql://127.0.0.1:5433/zhixing?client_encoding=UTF8");
        config.setUsername("postgres");
        config.setPassword("postgres");
        config.setMaximumPoolSize(2);
        dataSource = new HikariDataSource(config);
        jdbcTemplate = new JdbcTemplate(dataSource);
        service = new PgVectorRetrieverService(jdbcTemplate,
                new TransactionTemplate(new DataSourceTransactionManager(dataSource)));
        clean();
        insert("st6-v1", COLLECTION, axis(1.0f, 0.0f, 0.0f));
        insert("st6-v3", COLLECTION, axis(1.0f, 1.0f, 0.0f));
        insert("st6-v2", COLLECTION, axis(0.0f, 1.0f, 0.0f));
        insert("st6-other", "st6-other-collection", axis(1.0f, 0.0f, 0.0f));
    }

    @AfterAll
    static void tearDown() {
        clean();
        if (dataSource != null) {
            dataSource.close();
        }
    }

    private static float[] axis(float x, float y, float z) {
        float[] vector = new float[DIM];
        vector[0] = x;
        vector[1] = y;
        vector[2] = z;
        return vector;
    }

    private static void insert(String id, String collection, float[] embedding) {
        jdbcTemplate.update(
                "INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) "
                        + "VALUES (?, ?, ?, ?::jsonb, ?::vector)",
                id, collection, "content-" + id, "{\"doc_id\":\"st6-doc\"}",
                PgVectorStoreService.toVectorLiteral(embedding));
    }

    private static void clean() {
        jdbcTemplate.update("DELETE FROM t_knowledge_vector WHERE collection_name = ANY(?::text[])",
                "{\"st6-retrieve-collection\",\"st6-other-collection\"}");
    }

    @Test
    void retrieveRanksByCosineSimilarityAndLimitsTopK() {
        // 查询向量不归一化（放大 5 倍）：L2 归一化后 1 - 余弦距离仍是余弦相似度
        float[] query = axis(5.0f, 0.0f, 0.0f);
        List<RetrievedChunk> results = service.retrieve(List.of(COLLECTION), query, 2);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getId()).isEqualTo("st6-v1");
        assertThat(results.get(1).getId()).isEqualTo("st6-v3");
        assertThat(results.get(0).getScore()).isCloseTo(1.0f, within(0.01f));
        assertThat(results.get(1).getScore()).isCloseTo((float) (1 / Math.sqrt(2)), within(0.01f));
        assertThat(results).extracting(RetrievedChunk::getCollectionName).containsOnly(COLLECTION);
    }

    @Test
    void retrieveFiltersByCollectionScope() {
        List<RetrievedChunk> results = service.retrieve(List.of("st6-other-collection"), axis(1.0f, 0.0f, 0.0f), 5);
        assertThat(results).extracting(RetrievedChunk::getId).containsExactly("st6-other");
    }

    @Test
    void retrieveHandlesEmptyInputs() {
        assertThat(service.retrieve(List.of(), axis(1.0f, 0.0f, 0.0f), 5)).isEmpty();
        assertThat(service.retrieve(List.of(COLLECTION), null, 5)).isEmpty();
        assertThat(service.retrieve(List.of(COLLECTION), axis(1.0f, 0.0f, 0.0f), 0)).isEmpty();
    }
}
