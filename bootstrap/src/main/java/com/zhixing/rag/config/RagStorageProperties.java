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

import lombok.Data;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 对象存储配置（rag.storage.*，config.md §6.1）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag.storage")
public class RagStorageProperties {

    /** 可选 s3（rustfs/minio）/ oss（阿里云） */
    private String type = "s3";

    /** 全局知识库桶（私有） */
    private String kbBucket = "zhixing-sources";

    /** 多模态资产桶（公共读） */
    private String assetBucket = "zhixing-assets";

    private S3 s3 = new S3();

    private Oss oss = new Oss();

    @Data
    public static class S3 {
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String region = "us-east-1";
        private Boolean pathStyle = true;
        private String publicUrl;
    }

    @Data
    public static class Oss {
        private String endpoint;
        private String accessKey;
        private String secretKey;
        private String region;
        private String publicUrl;
    }
}
