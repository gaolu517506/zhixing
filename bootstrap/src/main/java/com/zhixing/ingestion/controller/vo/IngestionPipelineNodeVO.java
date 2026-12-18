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

package com.zhixing.ingestion.controller.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 流水线节点 VO（endpoints.md §10.1 契约：id/nodeId/nodeType/settings/condition/nextNodeId）。
 * settings/condition 为 JSON 对象（反序列化后的结构）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionPipelineNodeVO {

    /** 节点行主键 */
    private String id;

    /** 节点标识 */
    private String nodeId;

    /** 节点类型 */
    private String nodeType;

    /** 节点配置（JSON 对象） */
    private Object settings;

    /** 执行条件（JSON 对象） */
    private Object condition;

    /** 下一个节点 ID */
    private String nextNodeId;
}
