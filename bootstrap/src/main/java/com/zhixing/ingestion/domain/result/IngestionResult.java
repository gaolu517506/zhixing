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

package com.zhixing.ingestion.domain.result;

import com.zhixing.ingestion.domain.enums.IngestionStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 摄取任务执行结果（/ingestion/tasks 与 /ingestion/tasks/upload 响应体契约）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionResult {

    /** 任务 ID */
    private String taskId;

    /** 流水线 ID */
    private String pipelineId;

    /** 状态（序列化为小写串） */
    private IngestionStatus status;

    /** 分块数量 */
    private Integer chunkCount;

    /** 消息 */
    private String message;
}
