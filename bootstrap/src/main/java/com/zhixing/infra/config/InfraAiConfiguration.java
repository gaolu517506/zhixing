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
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.alibaba.ttl.threadpool.TtlExecutors;
import com.zhixing.infra.chat.BaiLianChatClient;
import com.zhixing.infra.chat.ChatClient;
import com.zhixing.infra.chat.DeepSeekChatClient;
import com.zhixing.infra.chat.LLMService;
import com.zhixing.infra.chat.RoutingLLMService;
import com.zhixing.infra.chat.SiliconFlowChatClient;
import com.zhixing.infra.chat.StreamAsyncExecutor;
import com.zhixing.infra.chat.ZhipuChatClient;
import com.zhixing.infra.embedding.AbstractOpenAIStyleEmbeddingClient;
import com.zhixing.infra.embedding.EmbeddingClient;
import com.zhixing.infra.embedding.EmbeddingService;
import com.zhixing.infra.embedding.RoutingEmbeddingService;
import com.zhixing.infra.embedding.SiliconFlowEmbeddingClient;
import com.zhixing.infra.model.ModelHealthStore;
import com.zhixing.infra.rerank.BaiLianRerankClient;
import com.zhixing.infra.rerank.NoopRerankClient;
import com.zhixing.infra.rerank.RerankClient;
import com.zhixing.infra.rerank.RerankService;
import com.zhixing.infra.rerank.RoutingRerankService;
import com.zhixing.infra.token.HeuristicTokenCounterService;
import com.zhixing.infra.token.TokenCounterService;
import com.zhixing.infra.vlm.RoutingVlmService;
import com.zhixing.infra.vlm.VlmService;

import lombok.extern.slf4j.Slf4j;
import okhttp3.OkHttpClient;

import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * infra-ai 的 Spring 装配层（v1.1.4 裁决，ST-5 交付；infra-ai 模块本身保持无 Spring 装配类）：
 * 以容器内 {@link AIModelProperties}（ai.* 配置唯一配置源）组装五个服务 Bean——
 * LLMService / EmbeddingService / RerankService / VlmService / TokenCounterService；
 * 不暴露客户端与线程池 Bean（流式执行池由本配置类持有并在上下文关闭时 shutdown）。
 * 约束：四家供应商基线（bailian/siliconflow/deepseek/zhipu）；API key 为空串不阻断启动
 * （空白 key 由客户端不带鉴权头）；缺 provider 配置/非法候选 fail-fast。
 */
@Slf4j
@Configuration
public class InfraAiConfiguration implements DisposableBean {

    private static final AtomicInteger STREAM_THREAD_SEQ = new AtomicInteger();

    private final AtomicReference<ExecutorService> streamPool = new AtomicReference<>();

    // ================= LLMService =================

    @Bean
    public LLMService llmService(AIModelProperties properties) {
        AIModelProperties.Chat chat = properties.getChat();
        if (chat == null || chat.getCandidates() == null || chat.getCandidates().isEmpty()) {
            throw new IllegalArgumentException("ai.chat.candidates 不能为空");
        }
        List<ChatClient> clients = new ArrayList<>();
        for (AIModelProperties.Chat.Candidate candidate : chat.getCandidates()) {
            clients.add(buildChatClient(properties, candidate));
        }
        Map<String, Long> tierTimeoutMs = new LinkedHashMap<>();
        if (chat.getTiers() != null) {
            chat.getTiers().forEach((tier, config) -> tierTimeoutMs.put(tier, config.getTimeoutMs()));
        }
        ModelHealthStore healthStore = new ModelHealthStore(
                properties.getSelection().getFailureThreshold(),
                properties.getSelection().getOpenDurationMs());
        return new RoutingLLMService(clients, chat.toTierCandidates(), chat.toCandidateTargets(),
                healthStore, tierTimeoutMs, pooledStreamExecutor(),
                chat.getDefaultTier(), chat.getDeepThinkingTier());
    }

    private ChatClient buildChatClient(AIModelProperties properties, AIModelProperties.Chat.Candidate candidate) {
        String chatPath = requireEndpoint(properties, candidate.getProvider(), "chat");
        AIModelProperties.ProviderConfig provider = requireProvider(properties, candidate.getProvider());
        String baseUrl = provider.getUrl();
        String apiKey = nullToEmpty(provider.getApiKey());
        String model = candidate.getModel();
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("ai.chat.candidates 候选缺少 model: " + candidate.getId());
        }
        return switch (candidate.getProvider()) {
            case BaiLianChatClient.PROVIDER -> new BaiLianChatClient(baseUrl, apiKey, chatPath, model);
            case SiliconFlowChatClient.PROVIDER -> new SiliconFlowChatClient(baseUrl, apiKey, chatPath, model);
            case DeepSeekChatClient.PROVIDER -> new DeepSeekChatClient(baseUrl, apiKey, chatPath, model);
            case ZhipuChatClient.PROVIDER -> new ZhipuChatClient(baseUrl, apiKey, chatPath, model);
            default -> throw new IllegalArgumentException("不支持的 chat 供应商候选: " + candidate.getProvider());
        };
    }

    /**
     * 模型流式输出池（TtlExecutors 包装；不暴露为 Spring Bean，由本配置类持有生命周期）。
     */
    private StreamAsyncExecutor pooledStreamExecutor() {
        int poolSize = Math.max(4, Runtime.getRuntime().availableProcessors());
        ExecutorService pool = Executors.newFixedThreadPool(poolSize, runnable -> {
            Thread thread = new Thread(runnable, "infra-ai-stream-" + STREAM_THREAD_SEQ.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        streamPool.set(pool);
        ExecutorService ttlPool = TtlExecutors.getTtlExecutorService(pool);
        return ttlPool::execute;
    }

    // ================= EmbeddingService =================

    @Bean
    public EmbeddingService embeddingService(AIModelProperties properties) {
        AIModelProperties.Embedding embedding = properties.getEmbedding();
        if (embedding == null || embedding.getCandidates() == null || embedding.getCandidates().isEmpty()) {
            throw new IllegalArgumentException("ai.embedding.candidates 不能为空");
        }
        List<AIModelProperties.Embedding.EmbeddingCandidate> candidates = new ArrayList<>(embedding.getCandidates());
        candidates.sort(Comparator.comparingInt(AIModelProperties.Embedding.EmbeddingCandidate::getPriority));
        int configuredDimension = resolveEmbeddingDimension(embedding, candidates);
        List<EmbeddingClient> clients = new ArrayList<>();
        for (AIModelProperties.Embedding.EmbeddingCandidate candidate : candidates) {
            String embeddingPath = requireEndpoint(properties, candidate.getProvider(), "embedding");
            AIModelProperties.ProviderConfig provider = requireProvider(properties, candidate.getProvider());
            String baseUrl = provider.getUrl();
            String apiKey = nullToEmpty(provider.getApiKey());
            if (candidate.getModel() == null || candidate.getModel().isBlank()) {
                throw new IllegalArgumentException("ai.embedding.candidates 候选缺少 model: " + candidate.getId());
            }
            clients.add(switch (candidate.getProvider()) {
                case SiliconFlowEmbeddingClient.PROVIDER -> new SiliconFlowEmbeddingClient(
                        baseUrl, apiKey, embeddingPath, candidate.getModel(), candidate.getDimension());
                case "bailian" -> new BailianEmbeddingClient(
                        baseUrl, apiKey, embeddingPath, candidate.getModel(), candidate.getDimension());
                default -> throw new IllegalArgumentException(
                        "不支持的 embedding 供应商候选: " + candidate.getProvider());
            });
        }
        return new RoutingEmbeddingService(clients, configuredDimension);
    }

    private int resolveEmbeddingDimension(AIModelProperties.Embedding embedding,
                                          List<AIModelProperties.Embedding.EmbeddingCandidate> sortedCandidates) {
        return sortedCandidates.stream()
                .filter(candidate -> candidate.getId() != null
                        && candidate.getId().equals(embedding.getDefaultModel()))
                .findFirst()
                .orElse(sortedCandidates.get(0))
                .getDimension();
    }

    /**
     * bailian 嵌入客户端：IA-4 验收裁定「由 Abstract 类在装配时实例化」，
     * 以私有静态子类绑定 provider 标识与 endpoints.embedding 端点。
     */
    private static final class BailianEmbeddingClient extends AbstractOpenAIStyleEmbeddingClient {

        private static final String PROVIDER = "bailian";

        private BailianEmbeddingClient(String baseUrl, String apiKey, String embeddingsPath, String model,
                                       int dimension) {
            super(baseUrl, apiKey, embeddingsPath, model, dimension);
        }

        @Override
        public String provider() {
            return PROVIDER;
        }
    }

    // ================= RerankService =================

    @Bean
    public RerankService rerankService(AIModelProperties properties) {
        AIModelProperties.Rerank rerank = properties.getRerank();
        if (rerank == null || rerank.getCandidates() == null || rerank.getCandidates().isEmpty()) {
            throw new IllegalArgumentException("ai.rerank.candidates 不能为空");
        }
        List<AIModelProperties.Rerank.RerankCandidate> candidates = new ArrayList<>(rerank.getCandidates());
        candidates.sort(Comparator.comparingInt(AIModelProperties.Rerank.RerankCandidate::getPriority));
        List<RerankClient> clients = new ArrayList<>();
        for (AIModelProperties.Rerank.RerankCandidate candidate : candidates) {
            if (NoopRerankClient.PROVIDER.equals(candidate.getProvider())) {
                clients.add(new NoopRerankClient());
                continue;
            }
            if (BaiLianRerankClient.PROVIDER.equals(candidate.getProvider())) {
                String rerankPath = requireEndpoint(properties, candidate.getProvider(), "rerank");
                AIModelProperties.ProviderConfig provider = requireProvider(properties, candidate.getProvider());
                clients.add(new BaiLianRerankClient(provider.getUrl(), nullToEmpty(provider.getApiKey()),
                        rerankPath, candidate.getModel(), defaultRerankHttpClient()));
                continue;
            }
            throw new IllegalArgumentException("不支持的 rerank 供应商候选: " + candidate.getProvider());
        }
        return new RoutingRerankService(clients);
    }

    private OkHttpClient defaultRerankHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
                .callTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
                .build();
    }

    // ================= VlmService =================

    @Bean
    public VlmService vlmService(AIModelProperties properties) {
        AIModelProperties.Vlm vlm = properties.getVlm();
        if (vlm == null || vlm.getCandidates() == null || vlm.getCandidates().isEmpty()) {
            throw new IllegalArgumentException("ai.vlm.candidates 不能为空");
        }
        AIModelProperties.Vlm.VlmCandidate candidate = vlm.getCandidates().stream()
                .filter(item -> item.getId() != null && item.getId().equals(vlm.getDefaultModel()))
                .findFirst()
                .orElse(vlm.getCandidates().get(0));
        String chatPath = requireEndpoint(properties, candidate.getProvider(), "chat");
        AIModelProperties.ProviderConfig provider = requireProvider(properties, candidate.getProvider());
        return new RoutingVlmService(provider.getUrl(), nullToEmpty(provider.getApiKey()),
                chatPath, candidate.getModel());
    }

    // ================= TokenCounterService =================

    @Bean
    public TokenCounterService tokenCounterService() {
        return new HeuristicTokenCounterService();
    }

    // ================= 解析与校验辅助 =================

    /**
     * 按供应商键取四家基线配置；未知供应商或缺失配置 fail-fast。
     */
    private AIModelProperties.ProviderConfig requireProvider(AIModelProperties properties, String providerKey) {
        AIModelProperties.Providers providers = properties.getProviders();
        if (providers == null || providerKey == null) {
            throw new IllegalArgumentException("缺少 ai.providers 配置");
        }
        AIModelProperties.ProviderConfig provider = switch (providerKey) {
            case "bailian" -> providers.getBailian();
            case "siliconflow" -> providers.getSiliconflow();
            case "deepseek" -> providers.getDeepseek();
            case "zhipu" -> providers.getZhipu();
            default -> throw new IllegalArgumentException("不支持的供应商: " + providerKey);
        };
        if (provider == null || provider.getUrl() == null || provider.getUrl().isBlank()) {
            throw new IllegalArgumentException("缺少供应商配置 ai.providers." + providerKey + ".url");
        }
        return provider;
    }

    /**
     * 取供应商端点路径（chat/embedding/rerank）；缺失 fail-fast。
     */
    private String requireEndpoint(AIModelProperties properties, String providerKey, String endpointKey) {
        AIModelProperties.ProviderConfig provider = requireProvider(properties, providerKey);
        AIModelProperties.ProviderConfig.Endpoints endpoints = provider.getEndpoints();
        String path = endpoints == null ? null : switch (endpointKey) {
            case "chat" -> endpoints.getChat();
            case "embedding" -> endpoints.getEmbedding();
            case "rerank" -> endpoints.getRerank();
            default -> null;
        };
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("供应商缺少端点配置 ai.providers." + providerKey
                    + ".endpoints." + endpointKey);
        }
        return path;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @Override
    public void destroy() {
        ExecutorService pool = streamPool.getAndSet(null);
        if (pool != null) {
            pool.shutdownNow();
        }
    }
}
