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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.infra.model.ChatTierConfigValidator;
import com.zhixing.infra.model.ModelTarget;

import jakarta.annotation.PostConstruct;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * ai.* 全部配置键的类型安全绑定（config.md §5 全键，字段名经 relaxed binding 映射
 * kebab-case 键：api-key → apiKey 等）——四供应商 providers（bailian/siliconflow/deepseek/zhipu）、
 * selection 熔断参数、stream 增量粒度、chat 三档 tiers、embedding/rerank/vlm 候选。
 *
 * <p>API Key 通道：进程环境变量占位符 {@code ${BAILIAN_API_KEY:}} 等（config.md §8，
 * 重建无 .env 加载器）；占位符为空时字段为空串，客户端构造时空白 key 不携带鉴权头。</p>
 *
 * <p>启动校验：绑定完成后 {@link PostConstruct} 调用 {@link ChatTierConfigValidator}
 * 校验档位候选引用完整性（fail-fast 启动失败）。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "ai")
public class AIModelProperties {

    private Providers providers = new Providers();

    private Selection selection = new Selection();

    private Stream stream = new Stream();

    private Chat chat = new Chat();

    private Embedding embedding = new Embedding();

    private Rerank rerank = new Rerank();

    private Vlm vlm = new Vlm();

    /**
     * 启动校验：tier 候选引用完整性（档位候选 ⊆ 全局候选池、默认/深度档位已定义）。
     */
    @PostConstruct
    void validateTierConfig() {
        ChatTierConfigValidator.validate(chat.toTierCandidates(), chat.candidateIds(),
                chat.defaultTier, chat.deepThinkingTier);
    }

    /**
     * ai.providers（四供应商，OpenAI 兼容端点）。
     */
    @Data
    public static class Providers {

        private ProviderConfig bailian;

        private ProviderConfig siliconflow;

        private ProviderConfig deepseek;

        private ProviderConfig zhipu;

        /**
         * 按配置键取供应商端点（未知键返回 null）。
         */
        public ProviderConfig of(String provider) {
            return switch (provider) {
                case "bailian" -> bailian;
                case "siliconflow" -> siliconflow;
                case "deepseek" -> deepseek;
                case "zhipu" -> zhipu;
                default -> null;
            };
        }
    }

    /**
     * 单供应商端点配置：url + api-key + 各能力端点路径。
     */
    @Data
    public static class ProviderConfig {

        private String url;

        private String apiKey;

        private Endpoints endpoints;

        @Data
        public static class Endpoints {

            private String chat;

            private String embedding;

            private String rerank;
        }
    }

    /**
     * ai.selection（选型熔断）：连续失败阈值 + 熔断打开时长（默认值对齐 config §5.2）。
     */
    @Data
    public static class Selection {

        private int failureThreshold = 2;

        private long openDurationMs = 30000L;
    }

    /**
     * ai.stream（SSE 增量聚合粒度）：yaml 权威值 1，代码兜底 5（契约仲裁注记）。
     */
    @Data
    public static class Stream {

        private int messageChunkSize = 1;
    }

    /**
     * ai.chat（全局候选池 + 三档 tiers + 默认/深度档位）。
     */
    @Data
    public static class Chat {

        private List<Candidate> candidates = new ArrayList<>();

        private String defaultTier = "standard";

        private String deepThinkingTier = "deep";

        private Map<String, TierConfig> tiers = new LinkedHashMap<>();

        @Data
        public static class Candidate {

            private String id;

            private String provider;

            private String model;

            private boolean supportsThinking;
        }

        @Data
        public static class TierConfig {

            private List<String> candidates = new ArrayList<>();

            private long timeoutMs;
        }

        /**
         * 转换为模型层档位候选表（装配接缝：RoutingLLMService 组装 ModelSelector 的数据源）。
         */
        public Map<String, List<String>> toTierCandidates() {
            Map<String, List<String>> result = new HashMap<>();
            tiers.forEach((tier, config) -> result.put(tier, config.getCandidates()));
            return result;
        }

        /**
         * 转换为模型层候选池（装配接缝：id → ModelTarget）。
         */
        public Map<String, ModelTarget> toCandidateTargets() {
            Map<String, ModelTarget> result = new HashMap<>();
            for (Candidate candidate : candidates) {
                result.put(candidate.getId(), new ModelTarget(candidate.getId(), candidate.getProvider(),
                        candidate.getModel()));
            }
            return result;
        }

        java.util.Set<String> candidateIds() {
            return java.util.Set.copyOf(candidates.stream().map(Candidate::getId).toList());
        }
    }

    /**
     * ai.embedding（默认维度 1536、批量路由）。
     */
    @Data
    public static class Embedding {

        private String defaultModel;

        private List<EmbeddingCandidate> candidates = new ArrayList<>();

        @Data
        public static class EmbeddingCandidate {

            private String id;

            private String provider;

            private String model;

            /**
             * 候选声明维度（引用 rag.default.dimension → 1536，契约钉死）。
             */
            private int dimension = 1536;

            private int priority;
        }
    }

    /**
     * ai.rerank（默认候选 + noop 兜底）。
     */
    @Data
    public static class Rerank {

        private String defaultModel;

        private List<RerankCandidate> candidates = new ArrayList<>();

        @Data
        public static class RerankCandidate {

            private String id;

            private String provider;

            private String model;

            private int priority;
        }
    }

    /**
     * ai.vlm（图生文候选）。
     */
    @Data
    public static class Vlm {

        private String defaultModel;

        private List<VlmCandidate> candidates = new ArrayList<>();

        @Data
        public static class VlmCandidate {

            private String id;

            private String provider;

            private String model;
        }
    }
}
