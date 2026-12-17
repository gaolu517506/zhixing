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
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 档位路由配置启动校验器断言：候选引用完整性 + 默认/深度档位存在性，违规 fail-fast。
 */
class ChatTierConfigValidatorTest {

    private static final Map<String, List<String>> TIERS = Map.of(
            "fast", List.of("qwen-flash", "deepseek-chat"),
            "standard", List.of("qwen4-max", "qwen-plus", "glm-4.7"),
            "deep", List.of("qwen4-max", "deepseek-reasoner"));

    private static final Set<String> CANDIDATES = Set.of(
            "qwen-flash", "qwen-plus", "qwen4-max", "glm-4.7", "deepseek-chat", "deepseek-reasoner");

    @Test
    void validConfigPasses() {
        assertDoesNotThrow(() -> ChatTierConfigValidator.validate(TIERS, CANDIDATES, "standard", "deep"));
    }

    @Test
    void tierReferencingUnknownCandidateIsRejected() {
        Map<String, List<String>> broken = Map.of("standard", List.of("qwen-plus", "no-such-model"));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ChatTierConfigValidator.validate(broken, CANDIDATES, "standard", "standard"));
        assertTrue(error.getMessage().contains("no-such-model"));
    }

    @Test
    void emptyTierCandidateListIsRejected() {
        Map<String, List<String>> broken = new java.util.HashMap<>(TIERS);
        broken.put("fast", List.of());
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ChatTierConfigValidator.validate(broken, CANDIDATES, "standard", "deep"));
        assertTrue(error.getMessage().contains("候选列表为空"));
    }

    @Test
    void unknownDefaultTierIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ChatTierConfigValidator.validate(TIERS, CANDIDATES, "turbo", "deep"));
        assertTrue(error.getMessage().contains("default-tier"));
    }

    @Test
    void unknownDeepThinkingTierIsRejected() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> ChatTierConfigValidator.validate(TIERS, CANDIDATES, "standard", "ultra"));
        assertTrue(error.getMessage().contains("deep-thinking-tier"));
    }
}
