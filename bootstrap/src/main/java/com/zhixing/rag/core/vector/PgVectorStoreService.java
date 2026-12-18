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

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.EmbeddedChunk;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * pgvector 向量写入端（schema.md §4 逐字契约）：
 * 批量索引 SQL 逐字 `INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) VALUES (?, ?, ?, ?::jsonb, ?::vector)`；
 * 单分块 upsert 逐字 `ON CONFLICT (id) DO UPDATE SET ...`；
 * metadata 在唯一序列化点构造（ChunkMetadata.toMap() + JSONUtil 序列化），
 * 向量传 pgvector 文本字面量 `"[v1,v2,...]"` 经 `?::vector` 转型；
 * 按文档删除依赖 metadata GIN 索引（metadata-&gt;&gt;'doc_id'）；按 id 删除走 WHERE id = ANY(?::text[])。
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "pg", matchIfMissing = true)
public class PgVectorStoreService implements VectorStoreService {

    private static final String BATCH_INSERT_SQL =
            "INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) VALUES (?, ?, ?, ?::jsonb, ?::vector)";

    private static final String UPSERT_SQL =
            "INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) VALUES (?, ?, ?, ?::jsonb, ?::vector) "
                    + "ON CONFLICT (id) DO UPDATE SET collection_name = EXCLUDED.collection_name, content = EXCLUDED.content, "
                    + "metadata = EXCLUDED.metadata, embedding = EXCLUDED.embedding";

    private static final String DELETE_BY_DOC_SQL =
            "DELETE FROM t_knowledge_vector WHERE collection_name = ? AND metadata->>'doc_id' = ?";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public int index(List<Chunk> chunks, List<EmbeddedChunk> embeddedChunks) {
        if (chunks == null || chunks.isEmpty() || embeddedChunks == null
                || chunks.size() != embeddedChunks.size()) {
            return 0;
        }
        int[][] counts = jdbcTemplate.batchUpdate(BATCH_INSERT_SQL, chunks, 100,
                (PreparedStatement ps, Chunk chunk) -> {
                    EmbeddedChunk embedded = embeddedChunks.get(chunks.indexOf(chunk));
                    try {
                        ps.setString(1, chunk.getId());
                        ps.setString(2, chunk.getMetadata().getCollectionName());
                        ps.setString(3, chunk.getContent());
                        org.postgresql.util.PGobject metadata = new org.postgresql.util.PGobject();
                        metadata.setType("jsonb");
                        metadata.setValue(JSONUtil.toJsonStr(chunk.getMetadata().toMap()));
                        ps.setObject(4, metadata);
                        if (embedded.getEmbedding() != null) {
                            ps.setString(5, toVectorLiteral(embedded.getEmbedding()));
                        } else {
                            ps.setNull(5, Types.OTHER);
                        }
                    } catch (SQLException ex) {
                        throw new IllegalStateException("向量写入参数装配失败", ex);
                    }
                });
        log.info("向量索引写入 {} 条", counts.length);
        return counts.length;
    }

    @Override
    public int deleteByDocument(com.zhixing.core.chunk.model.ChunkMetadata metadata) {
        return jdbcTemplate.update(DELETE_BY_DOC_SQL, metadata.getCollectionName(), metadata.getDocId());
    }

    /**
     * 单分块 upsert（schema.md §4 逐字 SQL：ON CONFLICT (id) DO UPDATE SET ...）。
     */
    @Override
    public int upsert(Chunk chunk, EmbeddedChunk embeddedChunk) {
        return jdbcTemplate.update(UPSERT_SQL, ps -> {
            try {
                ps.setString(1, chunk.getId());
                ps.setString(2, chunk.getMetadata().getCollectionName());
                ps.setString(3, chunk.getContent());
                org.postgresql.util.PGobject metadata = new org.postgresql.util.PGobject();
                metadata.setType("jsonb");
                metadata.setValue(JSONUtil.toJsonStr(chunk.getMetadata().toMap()));
                ps.setObject(4, metadata);
                if (embeddedChunk != null && embeddedChunk.getEmbedding() != null) {
                    ps.setString(5, toVectorLiteral(embeddedChunk.getEmbedding()));
                } else {
                    ps.setNull(5, Types.OTHER);
                }
            } catch (SQLException ex) {
                throw new IllegalStateException("向量 upsert 参数装配失败", ex);
            }
        });
    }

    /**
     * 按 id 批量删除（参数化 text[] 等价改写 WHERE id IN (?, ...)）。
     */
    @Override
    public int deleteByIds(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        return jdbcTemplate.update("DELETE FROM t_knowledge_vector WHERE id = ANY(?::text[])",
                toTextArrayLiteral(ids));
    }

    /**
     * id 列表转 PostgreSQL text[] 字面量 {"a","b"}（转义内嵌双引号与反斜杠）。
     */
    static String toTextArrayLiteral(List<String> values) {
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.append('}').toString();
    }

    /**
     * 向量转 pgvector 文本字面量 "[v1,v2,...]"。
     */
    static String toVectorLiteral(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(embedding[i]);
        }
        return sb.append(']').toString();
    }
}
