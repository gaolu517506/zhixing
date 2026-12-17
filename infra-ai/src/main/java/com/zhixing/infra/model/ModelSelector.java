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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 模型选型器（策略数据源）：按档位解析 ai.chat.tiers 的有序候选表（优先级即表序），
 * 过滤熔断冷却中（OPEN）的候选产出降级链候选序列。
 *
 * <p>半开（HALF_OPEN）候选保留在序列中——是否放行探测由
 * {@link ModelHealthStore#tryAcquire} 在执行时刻独占裁决；本类只做视图过滤，无副作用。</p>
 */
public final class ModelSelector {

    private final Map<String, List<String>> tierCandidates;

    private final Map<String, ModelTarget> candidates;

    private final ModelHealthStore healthStore;

    public ModelSelector(Map<String, List<String>> tierCandidates, Map<String, ModelTarget> candidates,
            ModelHealthStore healthStore) {
        this.tierCandidates = Map.copyOf(tierCandidates);
        this.candidates = Map.copyOf(candidates);
        this.healthStore = Objects.requireNonNull(healthStore, "healthStore");
    }

    /**
     * 解析档位降级链：tier 候选表顺序即优先级，OPEN（冷却中）候选剔除。
     *
     * @param tier 档位名（fast/standard/deep）
     * @return 有序候选（可能为空——全部候选冷却中）
     * @throws IllegalArgumentException 未知档位
     */
    public List<ModelTarget> select(String tier) {
        List<String> orderedIds = tierCandidates.get(tier);
        if (orderedIds == null) {
            throw new IllegalArgumentException("未知档位: " + tier);
        }
        List<ModelTarget> result = new ArrayList<>(orderedIds.size());
        for (String id : orderedIds) {
            ModelTarget target = candidates.get(id);
            if (target == null) {
                throw new IllegalArgumentException("档位 " + tier + " 引用了未定义候选: " + id);
            }
            if (healthStore.state(id) == ModelHealthStore.CircuitState.OPEN) {
                continue; // 熔断冷却中，降级链直接跳过
            }
            result.add(target);
        }
        return result;
    }
}
