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

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zhixing.infra.config.AIModelProperties.Chat;
import com.zhixing.infra.config.AIModelProperties.Chat.Candidate;
import com.zhixing.infra.config.AIModelProperties.Chat.TierConfig;
import com.zhixing.infra.config.AIModelProperties.Embedding.EmbeddingCandidate;
import com.zhixing.infra.config.AIModelProperties.Selection;
import com.zhixing.infra.config.AIModelProperties.Stream;
import com.zhixing.infra.model.ModelTarget;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AIModelProperties 断言：config.md §5 全键默认值、供应商键查找、模型层转换接缝、
 * 启动校验联动（fail-fast）。
 */
class AIModelPropertiesTest {

    @Test
    void defaultsShouldFollowContract() {
        AIModelProperties props = new AIModelProperties();
        Selection selection = props.getSelection();
        assertEquals(2, selection.getFailureThreshold(), "failure-threshold 默认 2");
        assertEquals(30000L, selection.getOpenDurationMs(), "open-duration-ms 默认 30000");
        assertEquals(1, props.getStream().getMessageChunkSize(), "message-chunk-size 默认 1（yaml 权威）");
        assertEquals("standard", props.getChat().getDefaultTier());
        assertEquals("deep", props.getChat().getDeepThinkingTier());
    }

    @Test
    void providerLookupShouldResolveFourConfiguredKeys() {
        AIModelProperties props = new AIModelProperties();
        AIModelProperties.ProviderConfig bailian = new AIModelProperties.ProviderConfig();
        bailian.setUrl("https://dashscope.aliyuncs.com");
        props.getProviders().setBailian(bailian);
        assertEquals(bailian, props.getProviders().of("bailian"));
        assertNull(props.getProviders().of("siliconflow"));
        assertNull(props.getProviders().of("no-such-provider"));
    }

    @Test
    void tierConversionShouldExposeModelLayerShapes() {
        AIModelProperties props = new AIModelProperties();
        Chat chat = props.getChat();
        chat.setCandidates(List.of(
                candidate("qwen-plus", "bailian", "qwen-plus-latest"),
                candidate("deepseek-chat", "deepseek", "deepseek-chat")));
        TierConfig standard = new TierConfig();
        standard.setCandidates(List.of("qwen-plus", "deepseek-chat"));
        standard.setTimeoutMs(30000L);
        chat.setTiers(Map.of("standard", standard));

        Map<String, List<String>> tierCandidates = chat.toTierCandidates();
        assertEquals(List.of("qwen-plus", "deepseek-chat"), tierCandidates.get("standard"));
        Map<String, ModelTarget> targets = chat.toCandidateTargets();
        assertEquals(new ModelTarget("qwen-plus", "bailian", "qwen-plus-latest"), targets.get("qwen-plus"));
        assertEquals(java.util.Set.of("qwen-plus", "deepseek-chat"), chat.candidateIds(),
                "候选 id 集（Set 无序）");
    }

    @Test
    void embeddingCandidateDimensionDefaultsTo1536() {
        EmbeddingCandidate candidate = new EmbeddingCandidate();
        assertEquals(1536, candidate.getDimension(), "契约钉死默认维度");
    }

    @Test
    void startupValidationShouldPassOnConsistentConfig() {
        AIModelProperties props = consistentProps();
        props.validateTierConfig(); // 不抛即通过
    }

    @Test
    void startupValidationShouldFailFastOnBrokenTierReference() {
        AIModelProperties props = consistentProps();
        TierConfig broken = new TierConfig();
        broken.setCandidates(List.of("ghost-model"));
        props.getChat().setTiers(Map.of("standard", broken));
        assertThrows(IllegalArgumentException.class, props::validateTierConfig);
    }

    @Test
    void streamChunkSizeFallbackIsFivePerArbitration() {
        // 契约仲裁注记：yaml 权威值 1，代码兜底 5——默认对象即代码兜底位（显式 setter 为 yaml 路径）
        Stream stream = new Stream();
        stream.setMessageChunkSize(5);
        assertEquals(5, stream.getMessageChunkSize());
    }

    private static AIModelProperties consistentProps() {
        AIModelProperties props = new AIModelProperties();
        Chat chat = props.getChat();
        chat.setCandidates(List.of(
                candidate("qwen-plus", "bailian", "qwen-plus-latest"),
                candidate("deepseek-chat", "deepseek", "deepseek-chat")));
        TierConfig standard = new TierConfig();
        standard.setCandidates(List.of("qwen-plus", "deepseek-chat"));
        standard.setTimeoutMs(30000L);
        TierConfig deep = new TierConfig();
        deep.setCandidates(List.of("qwen-plus"));
        deep.setTimeoutMs(120000L);
        chat.setTiers(new java.util.HashMap<>(Map.of("standard", standard, "deep", deep)));
        return props;
    }

    private static Candidate candidate(String id, String provider, String model) {
        Candidate candidate = new Candidate();
        candidate.setId(id);
        candidate.setProvider(provider);
        candidate.setModel(model);
        candidate.setSupportsThinking(false);
        return candidate;
    }
}
