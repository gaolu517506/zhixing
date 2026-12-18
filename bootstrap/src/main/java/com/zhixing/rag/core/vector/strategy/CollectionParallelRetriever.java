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

package com.zhixing.rag.core.vector.strategy;

import java.util.Comparator;
import java.util.List;

import com.zhixing.framework.convention.RetrievedChunk;
import com.zhixing.rag.core.vector.VectorRetrieverService;

import lombok.RequiredArgsConstructor;

/**
 * 多集合并行检索策略：把多集合请求拆成逐集合调用并行执行，
 * 合并后按余弦相似度降序取总 TopK（单集合退化行为等价于直接调用）。
 */
@RequiredArgsConstructor
public class CollectionParallelRetriever implements VectorRetrieverService {

    private final VectorRetrieverService delegate;

    @Override
    public List<RetrievedChunk> retrieve(List<String> collectionNames, float[] queryVector, int topK) {
        if (collectionNames == null || collectionNames.isEmpty() || queryVector == null || topK <= 0) {
            return List.of();
        }
        if (collectionNames.size() == 1) {
            return delegate.retrieve(collectionNames, queryVector, topK);
        }
        return collectionNames.parallelStream()
                .flatMap(name -> delegate.retrieve(List.of(name), queryVector, topK).stream())
                .sorted(Comparator.comparing((RetrievedChunk chunk) -> chunk.getScore() == null
                        ? Float.MIN_VALUE : chunk.getScore()).reversed())
                .limit(topK)
                .toList();
    }
}
