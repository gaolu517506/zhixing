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

package com.zhixing.ingestion.controller.request;

import java.util.Map;

import lombok.Data;

/**
 * 创建采集任务请求（endpoints.md §10.2 契约：pipelineId + source + metadata + vectorSpaceId）。
 * source 三种 JSON 形态（type/location/fileName/credentials）以嵌套类承接。
 */
@Data
public class IngestionTaskCreateRequest {

    /** 流水线 ID */
    private String pipelineId;

    /** 文档源 */
    private SourceRequest source;

    /** 任务扩展元数据（indexer metadataFields 取值来源） */
    private Map<String, Object> metadata;

    /** 向量空间 ID（logicalName/namespace） */
    private VectorSpaceId vectorSpaceId;

    /** 文档源请求（type: file/url/feishu） */
    @Data
    public static class SourceRequest {

        private String type;

        private String location;

        private String fileName;

        private Map<String, String> credentials;
    }

    /** 向量空间 ID */
    @Data
    public static class VectorSpaceId {

        private String logicalName;

        private String namespace;
    }
}
