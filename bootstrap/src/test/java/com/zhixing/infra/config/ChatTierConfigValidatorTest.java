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

package com.zhixing.infra.config;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ai.* 配置绑定与启动校验联动（bootstrap 侧集成视角，IA-5 车道例外）：
 * kebab-case 键经 Spring Binder 真实绑定到 AIModelProperties（api-key→apiKey、
 * open-duration-ms→openDurationMs、supports-thinking→supportsThinking 等），
 * 绑定结果通过 {@code validateTierConfig} 启动校验；坏配置 fail-fast。
 */
class ChatTierConfigValidatorTest {

    /**
     * 模拟 config.md §5 全键 yaml（kebab-case 键 + 环境变量占位符形态）。
     */
    private static Map<String, Object> fullContractYaml() {
        Map<String, Object> yaml = new HashMap<>();
        yaml.put("ai.providers.bailian.url", "https://dashscope.aliyuncs.com");
        yaml.put("ai.providers.bailian.api-key", "${BAILIAN_API_KEY:}");
        yaml.put("ai.providers.bailian.endpoints.chat", "/compatible-mode/v1/chat/completions");
        yaml.put("ai.providers.bailian.endpoints.embedding", "/compatible-mode/v1/embeddings");
        yaml.put("ai.providers.bailian.endpoints.rerank",
                "/api/v1/services/rerank/text-rerank/text-rerank");
        yaml.put("ai.providers.siliconflow.url", "https://api.siliconflow.cn");
        yaml.put("ai.providers.siliconflow.api-key", "${SILICONFLOW_API_KEY:}");
        yaml.put("ai.providers.siliconflow.endpoints.chat", "/v1/chat/completions");
        yaml.put("ai.providers.deepseek.url", "https://api.deepseek.com");
        yaml.put("ai.providers.deepseek.api-key", "${DEEPSEEK_API_KEY:}");
        yaml.put("ai.providers.deepseek.endpoints.chat", "/chat/completions");
        yaml.put("ai.providers.zhipu.url", "https://open.bigmodel.cn");
        yaml.put("ai.providers.zhipu.api-key", "${ZHIPU_API_KEY:}");
        yaml.put("ai.providers.zhipu.endpoints.chat", "/api/paas/v4/chat/completions");
        yaml.put("ai.selection.failure-threshold", 2);
        yaml.put("ai.selection.open-duration-ms", 30000L);
        yaml.put("ai.stream.message-chunk-size", 1);
        yaml.put("ai.chat.candidates[0].id", "qwen-plus");
        yaml.put("ai.chat.candidates[0].provider", "bailian");
        yaml.put("ai.chat.candidates[0].model", "qwen-plus-latest");
        yaml.put("ai.chat.candidates[1].id", "deepseek-chat");
        yaml.put("ai.chat.candidates[1].provider", "deepseek");
        yaml.put("ai.chat.candidates[1].model", "deepseek-chat");
        yaml.put("ai.chat.default-tier", "standard");
        yaml.put("ai.chat.deep-thinking-tier", "deep");
        yaml.put("ai.chat.tiers.standard.candidates[0]", "qwen-plus");
        yaml.put("ai.chat.tiers.standard.candidates[1]", "deepseek-chat");
        yaml.put("ai.chat.tiers.standard.timeout-ms", 30000L);
        yaml.put("ai.chat.tiers.deep.candidates[0]", "qwen-plus");
        yaml.put("ai.chat.tiers.deep.timeout-ms", 120000L);
        yaml.put("ai.embedding.default-model", "qwen-emb-8b");
        yaml.put("ai.embedding.candidates[0].id", "qwen-emb-8b");
        yaml.put("ai.embedding.candidates[0].provider", "siliconflow");
        yaml.put("ai.embedding.candidates[0].model", "Qwen/Qwen3-Embedding-8B");
        yaml.put("ai.embedding.candidates[0].dimension", 1536);
        yaml.put("ai.embedding.candidates[0].priority", 1);
        yaml.put("ai.rerank.default-model", "qwen3-rerank");
        yaml.put("ai.rerank.candidates[0].id", "qwen3-rerank");
        yaml.put("ai.rerank.candidates[0].provider", "bailian");
        yaml.put("ai.rerank.candidates[0].model", "qwen3-rerank");
        yaml.put("ai.rerank.candidates[0].priority", 1);
        yaml.put("ai.rerank.candidates[1].id", "rerank-noop");
        yaml.put("ai.rerank.candidates[1].provider", "noop");
        yaml.put("ai.rerank.candidates[1].model", "noop");
        yaml.put("ai.rerank.candidates[1].priority", 100);
        yaml.put("ai.vlm.default-model", "qwen-vl-max");
        yaml.put("ai.vlm.candidates[0].id", "qwen-vl-max");
        yaml.put("ai.vlm.candidates[0].provider", "bailian");
        yaml.put("ai.vlm.candidates[0].model", "qwen-vl-max");
        return yaml;
    }

    private static AIModelProperties bindContractYaml() {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(
                new MapPropertySource("contract-yaml", fullContractYaml()));
        AIModelProperties properties = new AIModelProperties();
        org.springframework.boot.context.properties.bind.Binder.get(environment)
                .bind("ai", org.springframework.boot.context.properties.bind.Bindable.ofInstance(properties));
        return properties;
    }

    @Test
    void fullContractKeysShouldBindWithRelaxedKebabCase() {
        AIModelProperties props = bindContractYaml();
        assertEquals("https://dashscope.aliyuncs.com", props.getProviders().getBailian().getUrl());
        assertEquals("", props.getProviders().getBailian().getApiKey(),
                "api-key → apiKey（占位符 ${BAILIAN_API_KEY:} 经 Environment 解析，环境变量未设时空串——真实生产语义）");
        assertEquals("/compatible-mode/v1/chat/completions",
                props.getProviders().getBailian().getEndpoints().getChat());
        assertEquals("/chat/completions", props.getProviders().getDeepseek().getEndpoints().getChat());
        assertEquals("/api/paas/v4/chat/completions", props.getProviders().getZhipu().getEndpoints().getChat());
        assertEquals(2, props.getSelection().getFailureThreshold());
        assertEquals(30000L, props.getSelection().getOpenDurationMs(), "open-duration-ms → openDurationMs");
        assertEquals(1, props.getStream().getMessageChunkSize(), "message-chunk-size → messageChunkSize");
        assertEquals(2, props.getChat().getCandidates().size());
        assertEquals(30000L, props.getChat().getTiers().get("standard").getTimeoutMs(),
                "timeout-ms → timeoutMs");
        assertEquals("standard", props.getChat().getDefaultTier());
        assertEquals("deep", props.getChat().getDeepThinkingTier());
        assertEquals(1536, props.getEmbedding().getCandidates().get(0).getDimension());
        assertEquals(100, props.getRerank().getCandidates().get(1).getPriority(), "noop 兜底 priority");
        assertEquals("qwen-vl-max", props.getVlm().getCandidates().get(0).getModel());
    }

    @Test
    void boundContractConfigShouldPassStartupValidation() {
        AIModelProperties props = bindContractYaml();
        props.validateTierConfig(); // 不抛即通过
    }

    @Test
    void brokenTierReferenceShouldFailStartup() {
        Map<String, Object> yaml = fullContractYaml();
        yaml.put("ai.chat.tiers.fast.candidates[0]", "ghost-model");
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("broken-yaml", yaml));
        AIModelProperties properties = new AIModelProperties();
        org.springframework.boot.context.properties.bind.Binder.get(environment)
                .bind("ai", org.springframework.boot.context.properties.bind.Bindable.ofInstance(properties));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                properties::validateTierConfig);
        assertTrue(error.getMessage().contains("ghost-model"));
    }
}
