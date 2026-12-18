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

import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.DropCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Milvus 向量空间管理（rag.vector.type=milvus 条件装配）：按 VectorSpaceSpec
 * 建 collection（维度/度量），删除集合即 drop collection。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "milvus")
public class MilvusVectorStoreAdmin implements VectorStoreAdmin {

    private final MilvusClientV2 milvusClient;

    @Override
    public void ensureVectorSpace(VectorSpaceSpec spec) {
        String collection = spec.getCollectionName();
        Boolean exists = milvusClient.hasCollection(HasCollectionReq.builder().collectionName(collection).build());
        if (Boolean.TRUE.equals(exists)) {
            return;
        }
        milvusClient.createCollection(CreateCollectionReq.builder()
                .collectionName(collection)
                .dimension(spec.getDimension() == null ? 1536 : spec.getDimension())
                .metricType(spec.getMetricType() == null ? "COSINE" : spec.getMetricType())
                .primaryFieldName("id")
                .vectorFieldName("embedding")
                .build());
        log.info("Milvus collection 已创建: {}", collection);
    }

    @Override
    public int dropVectorSpace(String collectionName) {
        Boolean exists = milvusClient.hasCollection(HasCollectionReq.builder().collectionName(collectionName).build());
        if (Boolean.TRUE.equals(exists)) {
            milvusClient.dropCollection(DropCollectionReq.builder().collectionName(collectionName).build());
            log.info("Milvus collection 已删除: {}", collectionName);
        }
        return 0;
    }
}
