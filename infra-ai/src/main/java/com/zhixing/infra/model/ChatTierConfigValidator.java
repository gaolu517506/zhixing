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
import java.util.Set;

/**
 * 档位路由配置启动校验器（config.md §5.4「启动时由 ChatTierConfigValidator 校验」）：
 * 校验 tier 候选引用完整性——档位候选必须存在于全局候选池、default-tier 与
 * deep-thinking-tier 必须是已定义档位；违规即抛 IllegalArgumentException（fail-fast 启动失败）。
 * 装配层（AIModelProperties 绑定后）于启动时调用。
 */
public final class ChatTierConfigValidator {

    private ChatTierConfigValidator() {
    }

    /**
     * @param tierCandidates 档位 → 有序候选 id 表（ai.chat.tiers）
     * @param candidateIds 全局候选池 id 集（ai.chat.candidates[].id）
     * @param defaultTier 默认档位名（ai.chat.default-tier）
     * @param deepThinkingTier 深度思考档位名（ai.chat.deep-thinking-tier）
     * @throws IllegalArgumentException 校验失败（明细逐条列入消息）
     */
    public static void validate(Map<String, List<String>> tierCandidates, Set<String> candidateIds,
            String defaultTier, String deepThinkingTier) {
        List<String> violations = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : tierCandidates.entrySet()) {
            String tier = entry.getKey();
            List<String> ids = entry.getValue();
            if (ids == null || ids.isEmpty()) {
                violations.add("档位 " + tier + " 候选列表为空");
                continue;
            }
            for (String id : ids) {
                if (!candidateIds.contains(id)) {
                    violations.add("档位 " + tier + " 引用了候选池中不存在的候选: " + id);
                }
            }
        }
        if (!tierCandidates.containsKey(defaultTier)) {
            violations.add("default-tier 未定义为档位: " + defaultTier);
        }
        if (!tierCandidates.containsKey(deepThinkingTier)) {
            violations.add("deep-thinking-tier 未定义为档位: " + deepThinkingTier);
        }
        if (!violations.isEmpty()) {
            throw new IllegalArgumentException("档位路由配置校验失败: " + String.join("; ", violations));
        }
    }
}
