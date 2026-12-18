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

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 向量空间规格：集合名 + 维度 + 相似度度量（PG 下共享表仅校验 HNSW 索引，
 * Milvus 下按此建 collection）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorSpaceSpec {

    /** 集合名 */
    private String collectionName;

    /** 向量维度（契约 1536） */
    private Integer dimension;

    /** 相似度度量（COSINE） */
    private String metricType;

    /**
     * 默认规格（1536 维 COSINE）。
     */
    public static VectorSpaceSpec of(String collectionName, Integer dimension) {
        return VectorSpaceSpec.builder()
                .collectionName(collectionName)
                .dimension(dimension == null ? 1536 : dimension)
                .metricType("COSINE")
                .build();
    }
}
