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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.ingestion.dao.entity.IngestionTaskNodeDO;
import com.zhixing.ingestion.dao.mapper.IngestionTaskNodeMapper;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.context.StructuredDocument;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.enums.IngestionStatus;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.pipeline.PipelineDefinition;
import com.zhixing.ingestion.domain.result.IngestionResult;
import com.zhixing.ingestion.domain.result.NodeResult;
import com.zhixing.ingestion.node.IngestionNode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 摄取引擎矩阵：链表执行顺序/条件跳过/失败终止/节点落库 + PipelineDefinition 链路校验。
 */
class IngestionEngineTest {

    @Test
    @DisplayName("按 nextNodeId 链表顺序执行（与节点声明序无关）")
    void executesInChainOrder() {
        List<String> executed = new ArrayList<>();
        IngestionTaskNodeMapper mapper = mock(IngestionTaskNodeMapper.class);
        IngestionEngine engine = engine(mapper,
                fakeNode(IngestionNodeType.FETCHER, "fetcher-1", executed),
                fakeNode(IngestionNodeType.PARSER, "parser-1", executed),
                fakeNode(IngestionNodeType.CHUNKER, "chunker-1", executed));
        PipelineDefinition definition = PipelineDefinition.builder().nodes(List.of(
                node("chunker-1", IngestionNodeType.CHUNKER, null, null),
                node("fetcher-1", IngestionNodeType.FETCHER, null, "parser-1"),
                node("parser-1", IngestionNodeType.PARSER, null, "chunker-1"))).build();

        IngestionContext context = context();
        IngestionResult result = engine.run(definition, context);

        assertThat(executed).containsExactly("fetcher-1", "parser-1", "chunker-1");
        assertThat(result.getStatus()).isEqualTo(IngestionStatus.SUCCESS);
        assertThat(context.getLogs()).hasSize(3);
        verify(mapper, times(3)).insert(any(IngestionTaskNodeDO.class));
    }

    @Test
    @DisplayName("条件不满足：节点跳过、落 skipped 记录、不中断后续")
    void conditionNotMetSkipsNode() {
        List<String> executed = new ArrayList<>();
        IngestionTaskNodeMapper mapper = mock(IngestionTaskNodeMapper.class);
        IngestionEngine engine = engine(mapper,
                fakeNode(IngestionNodeType.PARSER, "parser-1", executed),
                fakeNode(IngestionNodeType.ENHANCER, "enhancer-1", executed));
        PipelineDefinition definition = PipelineDefinition.builder().nodes(List.of(
                node("parser-1", IngestionNodeType.PARSER, null, "enhancer-1"),
                node("enhancer-1", IngestionNodeType.ENHANCER, Map.of("textNotEmpty", true), null))).build();
        IngestionContext context = context();

        IngestionResult result = engine.run(definition, context);

        assertThat(executed).containsExactly("parser-1");
        assertThat(result.getStatus()).isEqualTo(IngestionStatus.SUCCESS);
        ArgumentCaptor<IngestionTaskNodeDO> captor = ArgumentCaptor.forClass(IngestionTaskNodeDO.class);
        verify(mapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues().get(1).getStatus()).isEqualTo("skipped");
    }

    @Test
    @DisplayName("节点失败终止：后续节点不执行，整体 FAILED")
    void failureTerminatesChain() {
        List<String> executed = new ArrayList<>();
        IngestionTaskNodeMapper mapper = mock(IngestionTaskNodeMapper.class);
        IngestionEngine engine = engine(mapper,
                fakeNode(IngestionNodeType.PARSER, "parser-1", executed),
                failingNode(IngestionNodeType.ENHANCER, "enhancer-1", executed),
                fakeNode(IngestionNodeType.CHUNKER, "chunker-1", executed));
        PipelineDefinition definition = PipelineDefinition.builder().nodes(List.of(
                node("parser-1", IngestionNodeType.PARSER, null, "enhancer-1"),
                node("enhancer-1", IngestionNodeType.ENHANCER, null, "chunker-1"),
                node("chunker-1", IngestionNodeType.CHUNKER, null, null))).build();

        IngestionResult result = engine.run(definition, context());

        assertThat(executed).containsExactly("parser-1", "enhancer-1");
        assertThat(result.getStatus()).isEqualTo(IngestionStatus.FAILED);
        assertThat(result.getMessage()).contains("enhancer 节点失败").contains("模拟节点失败");
        verify(mapper, times(2)).insert(any(IngestionTaskNodeDO.class));
    }

    @Test
    @DisplayName("PipelineDefinition.resolveExecutionOrder：悬空引用/环路/多起始/重复/未连节点均拒绝")
    void chainValidation() {
        assertThatThrownBy(() -> PipelineDefinition.builder().nodes(List.of(
                node("a", IngestionNodeType.PARSER, null, "missing"))).build().resolveExecutionOrder())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("悬空");
        assertThatThrownBy(() -> PipelineDefinition.builder().nodes(List.of(
                node("a", IngestionNodeType.PARSER, null, "b"),
                node("b", IngestionNodeType.CHUNKER, null, "a"))).build().resolveExecutionOrder())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> PipelineDefinition.builder().nodes(List.of(
                node("a", IngestionNodeType.PARSER, null, null),
                node("b", IngestionNodeType.CHUNKER, null, null))).build().resolveExecutionOrder())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("起始节点");
        assertThatThrownBy(() -> PipelineDefinition.builder().nodes(List.of(
                node("a", IngestionNodeType.PARSER, null, null),
                node("a", IngestionNodeType.CHUNKER, null, null))).build().resolveExecutionOrder())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("重复");
        assertThatThrownBy(() -> PipelineDefinition.builder().nodes(List.of(
                node("a", IngestionNodeType.PARSER, null, null),
                node("b", IngestionNodeType.CHUNKER, null, "c"),
                node("c", IngestionNodeType.INDEXER, null, "b"))).build().resolveExecutionOrder())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("未连入");
    }

    private IngestionEngine engine(IngestionTaskNodeMapper mapper, IngestionNode... nodes) {
        return new IngestionEngine(List.of(nodes), new ConditionEvaluator(), mapper);
    }

    private IngestionContext context() {
        return IngestionContext.builder()
                .taskId("task-1")
                .pipelineId("pipeline-1")
                .document(new StructuredDocument())
                .build();
    }

    private NodeConfig node(String id, IngestionNodeType type, Map<String, Object> condition, String next) {
        return NodeConfig.builder()
                .nodeId(id).nodeType(type).condition(condition).nextNodeId(next)
                .settings(new LinkedHashMap<>())
                .build();
    }

    private IngestionNode fakeNode(IngestionNodeType type, String id, List<String> executed) {
        return new IngestionNode() {
            @Override
            public IngestionNodeType nodeType() {
                return type;
            }

            @Override
            protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
                executed.add(config.getNodeId());
                Map<String, Object> output = new LinkedHashMap<>();
                output.put("nodeId", id);
                return output;
            }
        };
    }

    private IngestionNode failingNode(IngestionNodeType type, String id, List<String> executed) {
        return new IngestionNode() {
            @Override
            public IngestionNodeType nodeType() {
                return type;
            }

            @Override
            protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
                executed.add(config.getNodeId());
                throw new IllegalStateException("模拟节点失败");
            }
        };
    }
}
