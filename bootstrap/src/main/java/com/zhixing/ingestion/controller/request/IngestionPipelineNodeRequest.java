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

import com.fasterxml.jackson.databind.JsonNode;

import lombok.Data;

/**
 * 流水线节点请求项（endpoints.md §10.1 契约）。
 */
@Data
public class IngestionPipelineNodeRequest {

    /** 节点标识（流水线内唯一） */
    private String nodeId;

    /** 节点类型（fetcher/parser/enhancer/enricher/chunker/indexer） */
    private String nodeType;

    /** 节点配置（任意 JSON） */
    private JsonNode settings;

    /** 执行条件（任意 JSON） */
    private JsonNode condition;

    /** 下一个节点 ID */
    private String nextNodeId;
}
