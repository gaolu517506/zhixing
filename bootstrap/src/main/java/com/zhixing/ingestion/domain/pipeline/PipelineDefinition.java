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

package com.zhixing.ingestion.domain.pipeline;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 流水线定义：节点配置列表 + 链表解析（按 nextNodeId 从首节点串成执行序）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PipelineDefinition {

    /** 流水线 ID */
    private String pipelineId;

    /** 流水线名称 */
    private String name;

    /** 节点配置（按创建序保存） */
    @Builder.Default
    private List<NodeConfig> nodes = new ArrayList<>();

    /**
     * 按 nextNodeId 解析执行链表：从无前驱的节点起步依次跟随 nextNodeId；
     * 存在悬空引用/环路时抛 IllegalStateException（不静默截断）。
     */
    public List<NodeConfig> resolveExecutionOrder() {
        if (nodes.isEmpty()) {
            return List.of();
        }
        Map<String, NodeConfig> byId = new LinkedHashMap<>();
        for (NodeConfig node : nodes) {
            if (node.getNodeId() == null || node.getNodeId().isBlank()) {
                throw new IllegalStateException("流水线节点缺少 nodeId");
            }
            if (byId.put(node.getNodeId(), node) != null) {
                throw new IllegalStateException("流水线节点 nodeId 重复: " + node.getNodeId());
            }
        }
        java.util.Set<String> referenced = new java.util.HashSet<>();
        for (NodeConfig node : nodes) {
            if (node.getNextNodeId() != null && !node.getNextNodeId().isBlank()) {
                if (!byId.containsKey(node.getNextNodeId())) {
                    throw new IllegalStateException("节点 nextNodeId 悬空引用: " + node.getNextNodeId());
                }
                referenced.add(node.getNextNodeId());
            }
        }
        List<NodeConfig> starts = nodes.stream()
                .filter(node -> !referenced.contains(node.getNodeId()))
                .toList();
        if (starts.size() != 1) {
            throw new IllegalStateException("流水线必须恰有一个起始节点，实际: " + starts.size());
        }
        List<NodeConfig> ordered = new ArrayList<>();
        java.util.Set<String> visited = new java.util.HashSet<>();
        NodeConfig current = starts.get(0);
        while (current != null) {
            if (!visited.add(current.getNodeId())) {
                throw new IllegalStateException("流水线存在环路: " + current.getNodeId());
            }
            ordered.add(current);
            String next = current.getNextNodeId();
            current = next == null || next.isBlank() ? null : byId.get(next);
        }
        if (ordered.size() != nodes.size()) {
            throw new IllegalStateException("流水线存在未连入链表的节点");
        }
        return ordered;
    }
}
