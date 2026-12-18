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

import java.util.LinkedHashMap;
import java.util.Map;

import com.zhixing.ingestion.domain.enums.IngestionStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单节点执行结果：状态/耗时/消息/输出表（落 t_ingestion_task_node.output_json）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeResult {

    /** 节点状态 */
    private IngestionStatus status;

    /** 耗时（毫秒） */
    private Long durationMs;

    /** 消息（成功摘要/失败说明） */
    private String message;

    /** 输出表（节点产出摘要，供 NodeOutputExtractor 与任务节点页） */
    @Builder.Default
    private Map<String, Object> output = new LinkedHashMap<>();

    /**
     * 成功结果工厂。
     */
    public static NodeResult success(long durationMs, String message, Map<String, Object> output) {
        return NodeResult.builder()
                .status(IngestionStatus.SUCCESS)
                .durationMs(durationMs)
                .message(message)
                .output(output == null ? new LinkedHashMap<>() : output)
                .build();
    }

    /**
     * 失败结果工厂。
     */
    public static NodeResult failed(long durationMs, String errorMessage) {
        return NodeResult.builder()
                .status(IngestionStatus.FAILED)
                .durationMs(durationMs)
                .message(errorMessage)
                .errorMessage(errorMessage)
                .build();
    }

    /** 错误信息（失败时） */
    private String errorMessage;
}
