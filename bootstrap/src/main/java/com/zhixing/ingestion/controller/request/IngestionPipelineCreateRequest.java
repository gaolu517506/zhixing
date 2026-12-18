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

import java.util.List;

import lombok.Data;

/**
 * 创建摄取流水线请求（endpoints.md §10.1 契约）。
 */
@Data
public class IngestionPipelineCreateRequest {

    /** 流水线名称 */
    private String name;

    /** 流水线描述 */
    private String description;

    /** 节点列表（按 nextNodeId 串成链路） */
    private List<IngestionPipelineNodeRequest> nodes;
}
