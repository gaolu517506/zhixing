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

import com.zhixing.rag.core.storage.ObjectStorageClient;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 对象存储桶初始化：启动时确保知识库桶 zhixing-sources 与资产桶 zhixing-assets 存在；
 * 存储不可达时仅告警不阻断启动。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorageInitializer implements ApplicationRunner {

    private final ObjectStorageClient objectStorageClient;
    private final RagStorageProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        ensureBucket(properties.getKbBucket());
        ensureBucket(properties.getAssetBucket());
    }

    private void ensureBucket(String bucket) {
        if (bucket == null || bucket.isBlank()) {
            return;
        }
        try {
            if (!objectStorageClient.bucketExists(bucket)) {
                objectStorageClient.createBucket(bucket);
            }
        } catch (Exception ex) {
            log.warn("对象存储桶初始化失败（跳过，不阻断启动） bucket={} 原因: {}", bucket, ex.getMessage());
        }
    }
}
