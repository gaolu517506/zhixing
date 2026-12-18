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

package com.zhixing.ingestion.domain.context;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 节点执行日志条目（t_ingestion_task.logs_json 的元素，任务 VO logs 字段）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeLog {

    /** 节点 ID */
    private String nodeId;

    /** 节点类型 */
    private String nodeType;

    /** 节点状态 */
    private String status;

    /** 耗时（毫秒） */
    private Long durationMs;

    /** 消息 */
    private String message;

    /** 错误信息 */
    private String errorMessage;
}
