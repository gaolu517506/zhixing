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

package com.zhixing.ingestion.engine;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.zhixing.ingestion.dao.entity.IngestionTaskNodeDO;
import com.zhixing.ingestion.dao.mapper.IngestionTaskNodeMapper;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.context.NodeLog;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.enums.IngestionStatus;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.pipeline.PipelineDefinition;
import com.zhixing.ingestion.domain.result.IngestionResult;
import com.zhixing.ingestion.domain.result.NodeResult;
import com.zhixing.ingestion.node.IngestionNode;

import cn.hutool.json.JSONUtil;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * 摄取流水线执行引擎：按 nextNodeId 链表顺序逐节点执行（条件不满足跳过），
 * 每节点落 t_ingestion_task_node 执行记录（状态/耗时/消息/输出 JSON）并追加 NodeLog；
 * 任一节点失败终止后续执行并返回 FAILED。
 */
@Slf4j
@Component
public class IngestionEngine {

    private final Map<IngestionNodeType, IngestionNode> nodes = new EnumMap<>(IngestionNodeType.class);
    private final ConditionEvaluator conditionEvaluator;
    private final IngestionTaskNodeMapper taskNodeMapper;

    public IngestionEngine(List<IngestionNode> nodeBeans, ConditionEvaluator conditionEvaluator,
                           IngestionTaskNodeMapper taskNodeMapper) {
        for (IngestionNode node : nodeBeans) {
            nodes.put(node.nodeType(), node);
        }
        this.conditionEvaluator = conditionEvaluator;
        this.taskNodeMapper = taskNodeMapper;
    }

    /**
     * 执行流水线。
     */
    public IngestionResult run(PipelineDefinition definition, IngestionContext context) {
        List<NodeConfig> order = definition.resolveExecutionOrder();
        int nodeOrder = 0;
        for (NodeConfig config : order) {
            nodeOrder++;
            if (!conditionEvaluator.evaluate(config.getCondition(), context)) {
                recordNode(context, config, nodeOrder, "skipped", 0L, "条件不满足，已跳过", null, null);
                context.getLogs().add(NodeLog.builder()
                        .nodeId(config.getNodeId()).nodeType(nodeTypeName(config))
                        .status("skipped").durationMs(0L).message("条件不满足，已跳过").build());
                continue;
            }
            IngestionNode node = nodes.get(config.getNodeType());
            if (node == null) {
                return fail(context, "节点类型未注册: " + config.getNodeType());
            }
            NodeResult result = node.execute(config, context);
            context.getNodeOutputs().put(config.getNodeId(), result.getOutput());
            context.getLogs().add(NodeLog.builder()
                    .nodeId(config.getNodeId())
                    .nodeType(nodeTypeName(config))
                    .status(result.getStatus().lower())
                    .durationMs(result.getDurationMs())
                    .message(result.getMessage())
                    .errorMessage(result.getErrorMessage())
                    .build());
            recordNode(context, config, nodeOrder, result.getStatus().lower(), result.getDurationMs(),
                    result.getMessage(), result.getErrorMessage(), result.getOutput());
            log.info("节点执行 {} ({}) status={} duration={}ms message={}", config.getNodeId(),
                    config.getNodeType(), result.getStatus().lower(), result.getDurationMs(), result.getMessage());
            if (result.getStatus() == IngestionStatus.FAILED) {
                return IngestionResult.builder()
                        .taskId(context.getTaskId())
                        .pipelineId(context.getPipelineId())
                        .status(IngestionStatus.FAILED)
                        .chunkCount(context.getChunks() == null ? 0 : context.getChunks().size())
                        .message(nodeTypeName(config) + " 节点失败: " + result.getErrorMessage())
                        .build();
            }
        }
        return IngestionResult.builder()
                .taskId(context.getTaskId())
                .pipelineId(context.getPipelineId())
                .status(IngestionStatus.SUCCESS)
                .chunkCount(context.getIndexedCount() != null
                        ? context.getIndexedCount()
                        : (context.getChunks() == null ? 0 : context.getChunks().size()))
                .message("流水线执行完成")
                .build();
    }

    private IngestionResult fail(IngestionContext context, String message) {
        return IngestionResult.builder()
                .taskId(context.getTaskId())
                .pipelineId(context.getPipelineId())
                .status(IngestionStatus.FAILED)
                .chunkCount(0)
                .message(message)
                .build();
    }

    private void recordNode(IngestionContext context, NodeConfig config, int nodeOrder,
                            String status, Long durationMs, String message, String errorMessage,
                            Map<String, Object> output) {
        IngestionTaskNodeDO node = IngestionTaskNodeDO.builder()
                .taskId(context.getTaskId())
                .pipelineId(context.getPipelineId())
                .nodeId(config.getNodeId())
                .nodeType(nodeTypeName(config))
                .nodeOrder(nodeOrder)
                .status(status)
                .durationMs(durationMs == null ? 0L : durationMs)
                .message(message)
                .errorMessage(errorMessage)
                .outputJson(output == null ? null : JSONUtil.toJsonStr(output))
                .build();
        taskNodeMapper.insert(node);
    }

    private String nodeTypeName(NodeConfig config) {
        return config.getNodeType() == null ? null : config.getNodeType().name().toLowerCase();
    }
}
