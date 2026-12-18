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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.core.chunk.model.ChunkDraft;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 流水线执行上下文：节点间共享的可变状态（文档源/结构化文档/分块草稿/节点输出表），
 * 引擎按链表推进时传递同一实例；nodeOutputs 供 ConditionEvaluator 与下游节点取值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionContext {

    /** 任务 ID */
    private String taskId;

    /** 流水线 ID */
    private String pipelineId;

    /** 文档源 */
    private DocumentSource source;

    /** 结构化文档（fetcher/parser/enhancer 逐步填充） */
    @Builder.Default
    private StructuredDocument document = new StructuredDocument();

    /** 分块草稿（chunker 产出） */
    @Builder.Default
    private List<ChunkDraft> chunks = new ArrayList<>();

    /** 已索引（写入向量库）条数 */
    private Integer indexedCount;

    /** 任务扩展元数据（metadataFields 取值来源） */
    @Builder.Default
    private Map<String, Object> metadata = new LinkedHashMap<>();

    /** 按 nodeId 的节点输出表（NodeResult.output） */
    @Builder.Default
    private Map<String, Object> nodeOutputs = new LinkedHashMap<>();

    /** 已执行节点日志（落 t_ingestion_task_node 与 logs_json） */
    @Builder.Default
    private List<NodeLog> logs = new ArrayList<>();

    /**
     * 便捷：取当前有效文本。
     */
    public String effectiveText() {
        return document.effectiveText();
    }
}
