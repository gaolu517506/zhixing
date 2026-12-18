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
import com.zhixing.rag.core.storage.OssObjectStorageClient;
import com.zhixing.rag.core.storage.S3ObjectStorageClient;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 对象存储客户端装配：按 rag.storage.type（s3 / oss）选实现。
 */
@Configuration
public class StorageClientConfig {

    @Bean
    public ObjectStorageClient objectStorageClient(RagStorageProperties properties) {
        String type = properties.getType() == null ? "s3" : properties.getType().toLowerCase();
        return switch (type) {
            case "s3" -> new S3ObjectStorageClient(properties);
            case "oss" -> new OssObjectStorageClient(properties);
            default -> throw new IllegalArgumentException("不支持的存储类型: " + properties.getType());
        };
    }
}
