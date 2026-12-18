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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import com.zhixing.infra.config.AIModelProperties;
import com.zhixing.infra.model.ModelHealthStore.CircuitState;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 配置到路由全链（bootstrap 侧集成视角，IA-5 车道例外）：ai.chat 配置绑定 →
 * 模型层形状转换（{@code toTierCandidates}/{@code toCandidateTargets}）→
 * {@link ModelSelector} 按配置优先级选择与熔断剔除。
 */
class ModelSelectorTest {

    private static AIModelProperties bindChatConfig() {
        Map<String, Object> yaml = new HashMap<>();
        yaml.put("ai.chat.candidates[0].id", "qwen-plus");
        yaml.put("ai.chat.candidates[0].provider", "bailian");
        yaml.put("ai.chat.candidates[0].model", "qwen-plus-latest");
        yaml.put("ai.chat.candidates[1].id", "deepseek-chat");
        yaml.put("ai.chat.candidates[1].provider", "deepseek");
        yaml.put("ai.chat.candidates[1].model", "deepseek-chat");
        yaml.put("ai.chat.candidates[2].id", "glm-4.7");
        yaml.put("ai.chat.candidates[2].provider", "zhipu");
        yaml.put("ai.chat.candidates[2].model", "glm-4.7");
        yaml.put("ai.chat.default-tier", "standard");
        yaml.put("ai.chat.deep-thinking-tier", "deep");
        yaml.put("ai.chat.tiers.standard.candidates[0]", "qwen-plus");
        yaml.put("ai.chat.tiers.standard.candidates[1]", "deepseek-chat");
        yaml.put("ai.chat.tiers.standard.candidates[2]", "glm-4.7");
        yaml.put("ai.chat.tiers.standard.timeout-ms", 30000L);
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("chat-yaml", yaml));
        AIModelProperties properties = new AIModelProperties();
        Binder.get(environment).bind("ai", Bindable.ofInstance(properties));
        return properties;
    }

    @Test
    void boundConfigShouldDriveSelectorPriorityOrder() {
        AIModelProperties props = bindChatConfig();
        ModelHealthStore health = new ModelHealthStore(
                props.getSelection().getFailureThreshold(), props.getSelection().getOpenDurationMs());
        ModelSelector selector = new ModelSelector(props.getChat().toTierCandidates(),
                props.getChat().toCandidateTargets(), health);

        assertEquals(List.of("qwen-plus", "deepseek-chat", "glm-4.7"),
                selector.select("standard").stream().map(ModelTarget::id).toList(),
                "配置表序即降级优先级");
    }

    @Test
    void circuitBrokenCandidateIsSkippedFromConfiguredChain() {
        AIModelProperties props = bindChatConfig();
        ModelHealthStore health = new ModelHealthStore(1, 60000L);
        health.recordFailure("deepseek-chat"); // 阈值 1：立即熔断
        assertEquals(CircuitState.OPEN, health.state("deepseek-chat"));
        ModelSelector selector = new ModelSelector(props.getChat().toTierCandidates(),
                props.getChat().toCandidateTargets(), health);

        assertEquals(List.of("qwen-plus", "glm-4.7"),
                selector.select("standard").stream().map(ModelTarget::id).toList(),
                "熔断冷却候选从配置降级链中剔除");
    }
}
