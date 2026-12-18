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

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * pgvector 向量空间管理（schema.md §4 逐字契约）：
 * ensureVectorSpace 自检 HNSW 索引缺失则兜底创建（idx_kv_embedding_hnsw，与
 * schema 内置 idx_kv_embedding 兼容共存）；dropVectorSpace 只删该 collection 的
 * 残留向量行，不动共享索引——PG 下所有知识库共享一张表，没有按 collection 建对象的概念。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "pg", matchIfMissing = true)
public class PgVectorStoreAdmin implements VectorStoreAdmin {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void ensureVectorSpace(VectorSpaceSpec spec) {
        ensureVectorSpace(spec == null ? "default" : spec.getCollectionName());
    }

    /**
     * 确保向量空间可用：HNSW 索引（vector_cosine_ops）不存在则 IF NOT EXISTS 兜底创建。
     */
    public void ensureVectorSpace(String collectionName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM pg_indexes WHERE indexname = 'idx_kv_embedding_hnsw'", Integer.class);
        if (count != null && count > 0) {
            return;
        }
        log.info("兜底创建 HNSW 索引 idx_kv_embedding_hnsw（collection={}）", collectionName);
        jdbcTemplate.execute("CREATE INDEX IF NOT EXISTS idx_kv_embedding_hnsw ON t_knowledge_vector USING hnsw (embedding vector_cosine_ops)");
    }

    /**
     * 删除该 collection 的残留向量行（不动共享 HNSW 索引）。
     *
     * @return 删除行数
     */
    @Override
    public int dropVectorSpace(String collectionName) {
        Integer deleted = jdbcTemplate.update("DELETE FROM t_knowledge_vector WHERE collection_name = ?", collectionName);
        log.info("清理 collection={} 残留向量 {} 行", collectionName, deleted);
        return deleted;
    }
}
