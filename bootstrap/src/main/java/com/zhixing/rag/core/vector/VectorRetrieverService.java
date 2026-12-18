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

import com.zhixing.framework.convention.RetrievedChunk;

/**
 * 向量检索契约：查询向量 L2 归一化后按余弦相似度在给定集合范围内取 TopK；
 * score 为余弦相似度（1 - 余弦距离），可直接用于融合排序。
 */
public interface VectorRetrieverService {

    /**
     * 检索集合范围内与查询向量最相似的 topK 条分块（score 降序）。
     *
     * @param collectionNames 集合名列表（空列表返回空结果）
     * @param queryVector     查询向量（实现内部 L2 归一化）
     * @param topK            整个范围的总 TopK
     */
    List<RetrievedChunk> retrieve(List<String> collectionNames, float[] queryVector, int topK);
}
