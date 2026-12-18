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

package com.zhixing.rag.config;

import com.zhixing.rag.core.vector.VectorSpaceSpec;
import com.zhixing.rag.core.vector.VectorStoreAdmin;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 默认向量空间初始化：启动时对 rag.default.collection-name 确保向量空间可用
 * （PG 兜底 HNSW 索引 / Milvus 建 collection）；失败仅告警不阻断启动。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorSpaceInitializer implements ApplicationRunner {

    private final VectorStoreAdmin vectorStoreAdmin;

    @Value("${rag.default.collection-name:zhixing_default_store}")
    private String defaultCollectionName;

    @Value("${rag.default.dimension:1536}")
    private int defaultDimension;

    @Override
    public void run(ApplicationArguments args) {
        try {
            vectorStoreAdmin.ensureVectorSpace(VectorSpaceSpec.of(defaultCollectionName, defaultDimension));
        } catch (Exception ex) {
            log.warn("向量空间初始化失败（跳过，不阻断启动）: {}", ex.getMessage());
        }
    }
}
