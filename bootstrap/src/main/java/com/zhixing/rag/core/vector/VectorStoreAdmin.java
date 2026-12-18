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

/**
 * 向量空间管理契约：确保向量空间可用（PG 兜底 HNSW 索引 / Milvus 建 collection）
 * 与删除某集合的残留向量。
 */
public interface VectorStoreAdmin {

    /**
     * 确保向量空间可用（幂等）。
     */
    void ensureVectorSpace(VectorSpaceSpec spec);

    /**
     * 删除集合的残留向量行；返回删除行数。
     */
    int dropVectorSpace(String collectionName);
}
