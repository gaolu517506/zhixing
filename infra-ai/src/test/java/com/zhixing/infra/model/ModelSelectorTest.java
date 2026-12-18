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

package com.zhixing.infra.model;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zhixing.infra.model.ModelHealthStore.CircuitState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 模型选型器断言：tier 候选表序即降级优先级、熔断冷却候选剔除、未知档位/候选 fail-fast。
 */
class ModelSelectorTest {

    private static ModelSelector selector(ModelHealthStore health) {
        Map<String, ModelTarget> candidates = Map.of(
                "a", new ModelTarget("a", "bailian", "m-a"),
                "b", new ModelTarget("b", "deepseek", "m-b"),
                "c", new ModelTarget("c", "zhipu", "m-c"));
        return new ModelSelector(Map.of("standard", List.of("a", "b", "c")), candidates, health);
    }

    @Test
    void preservesTierPriorityOrder() {
        ModelSelector selector = selector(new ModelHealthStore(2, 200L));
        assertEquals(List.of("a", "b", "c"),
                selector.select("standard").stream().map(ModelTarget::id).toList());
    }

    @Test
    void skipsOpenCandidates() {
        ModelHealthStore health = new ModelHealthStore(1, 300L);
        health.recordFailure("b"); // 阈值 1：b 立即熔断
        assertEquals(CircuitState.OPEN, health.state("b"));
        ModelSelector selector = selector(health);
        assertEquals(List.of("a", "c"),
                selector.select("standard").stream().map(ModelTarget::id).toList());
    }

    @Test
    void unknownTierThrows() {
        ModelSelector selector = selector(new ModelHealthStore(2, 200L));
        assertThrows(IllegalArgumentException.class, () -> selector.select("turbo"));
    }

    @Test
    void unknownCandidateInTierThrows() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        ModelSelector selector = new ModelSelector(Map.of("fast", List.of("a", "ghost")),
                Map.of("a", new ModelTarget("a", "bailian", "m-a")), health);
        assertThrows(IllegalArgumentException.class, () -> selector.select("fast"));
    }
}
