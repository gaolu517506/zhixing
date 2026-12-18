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

import java.util.List;

import com.zhixing.framework.convention.RetrievedChunk;
import com.zhixing.rag.core.vector.VectorRetrieverService;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 多集合并行检索策略测试：并行分集合调用后按 score 降序合并取总 topK；单集合直通委托。
 */
class CollectionParallelRetrieverTest {

    @Test
    void mergesScoresAcrossCollectionsAndLimitsTopK() {
        VectorRetrieverService delegate = (collections, query, topK) -> {
            String collection = collections.get(0);
            if ("col-a".equals(collection)) {
                return List.of(chunk("a1", "col-a", 0.9f), chunk("a2", "col-a", 0.3f));
            }
            return List.of(chunk("b1", "col-b", 0.8f), chunk("b2", "col-b", 0.1f));
        };
        CollectionParallelRetriever retriever = new CollectionParallelRetriever(delegate);

        List<RetrievedChunk> merged = retriever.retrieve(List.of("col-a", "col-b"), new float[] {1f}, 3);

        assertThat(merged).extracting(RetrievedChunk::getId).containsExactly("a1", "b1", "a2");
    }

    @Test
    void singleCollectionDelegatesDirectlyAndEmptyInputsReturnEmpty() {
        int[] calls = new int[1];
        VectorRetrieverService delegate = (collections, query, topK) -> {
            calls[0]++;
            assertThat(collections).containsExactly("only");
            return List.of(chunk("x", "only", 0.5f));
        };
        CollectionParallelRetriever retriever = new CollectionParallelRetriever(delegate);

        assertThat(retriever.retrieve(List.of("only"), new float[] {1f}, 2)).hasSize(1);
        assertThat(calls[0]).isEqualTo(1);
        assertThat(retriever.retrieve(List.of(), new float[] {1f}, 2)).isEmpty();
        assertThat(retriever.retrieve(List.of("only"), null, 2)).isEmpty();
    }

    private RetrievedChunk chunk(String id, String collection, float score) {
        return RetrievedChunk.builder().id(id).collectionName(collection).score(score).text("t-" + id).build();
    }
}
