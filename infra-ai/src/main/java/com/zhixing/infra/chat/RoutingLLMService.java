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

package com.zhixing.infra.chat;

import java.util.List;
import java.util.Map;

import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.model.ModelCaller;
import com.zhixing.infra.model.ModelHealthStore;
import com.zhixing.infra.model.ModelRoutingExecutor;
import com.zhixing.infra.model.ModelSelector;
import com.zhixing.infra.model.ModelTarget;

import lombok.extern.slf4j.Slf4j;

/**
 * 模型路由对话服务：{@link LLMService} 的档位路由实现——
 * fast/standard/deep 三档候选按优先级降级链调度（{@link ModelRoutingExecutor} 编排），
 * 档位超时（5s/30s/120s）控制首包探测切换边界，连续失败熔断（CLOSED→OPEN→HALF_OPEN，
 * {@link ModelHealthStore}）配合首包缓冲桥（{@link ProbeStreamBridge}）实现
 * 「拔掉主力供应商业务无感」：降级切换期用户端不见半截脏数据，只见最终一次正确流。
 *
 * <p>档位解析：默认档 {@code ai.chat.default-tier}（standard）；
 * {@code thinking=true} 的请求走 {@code ai.chat.deep-thinking-tier}（deep）；
 * 轻任务（标题/分类等）经 {@link #streamTier(String, ChatRequest, StreamCallback)} 显式指定档位。</p>
 */
@Slf4j
public class RoutingLLMService implements LLMService {

    /**
     * 三档档位名（ai.chat.tiers 配置键）。
     */
    public static final String TIER_FAST = "fast";

    public static final String TIER_STANDARD = "standard";

    public static final String TIER_DEEP = "deep";

    private final ModelRoutingExecutor routingExecutor;

    /**
     * 路由编排线程（模型流式输出池，TtlExecutors 包装保证上下文跨线程不丢）。
     */
    private final StreamAsyncExecutor executor;

    private final String defaultTier;

    private final String deepThinkingTier;

    public RoutingLLMService(ModelRoutingExecutor routingExecutor, StreamAsyncExecutor executor,
            String defaultTier, String deepThinkingTier) {
        this.routingExecutor = routingExecutor;
        this.executor = executor;
        this.defaultTier = defaultTier;
        this.deepThinkingTier = deepThinkingTier;
    }

    /**
     * 装配便利构造：从客户端列表 + 档位/候选/健康配置形状组装路由执行器
     * （AIModelProperties 绑定 ai.* 后由装配层调用；客户端按 provider+model 双键匹配候选）。
     */
    public RoutingLLMService(List<ChatClient> clients,
            Map<String, List<String>> tierCandidates,
            Map<String, ModelTarget> candidates,
            ModelHealthStore healthStore,
            Map<String, Long> tierTimeoutMs,
            StreamAsyncExecutor executor,
            String defaultTier, String deepThinkingTier) {
        this(new ModelRoutingExecutor(new ModelSelector(tierCandidates, candidates, healthStore),
                healthStore, chatClientCaller(clients), tierTimeoutMs, executor),
                executor, defaultTier, deepThinkingTier);
    }

    /**
     * 默认档流式对话：thinking=true 走深度思考档，其余走默认档。
     */
    @Override
    public StreamCancellationHandle stream(ChatRequest request, StreamCallback callback) {
        String tier = Boolean.TRUE.equals(request.getThinking()) ? deepThinkingTier : defaultTier;
        return streamTier(tier, request, callback);
    }

    /**
     * 显式档位流式对话：立即返回取消句柄（用户侧取消入口），编排与流读取在
     * {@link StreamAsyncExecutor} 上进行，流事件经回调通知（收尾三规则恰好其一）。
     */
    public StreamCancellationHandle streamTier(String tier, ChatRequest request, StreamCallback callback) {
        StreamCancellationHandle handle = StreamCancellationHandles.create();
        executor.execute(() -> routingExecutor.route(tier, request, handle, callback));
        return handle;
    }

    /**
     * ModelCaller 生产适配：候选 (provider, model) 双键定位具体客户端实例；
     * 未命中（装配缺漏）按候选失败处理——降级到下一候选并留 warn 日志，路由链不断。
     */
    private static ModelCaller chatClientCaller(List<ChatClient> clients) {
        List<ChatClient> snapshot = List.copyOf(clients);
        return (target, request, handle, callback) -> {
            for (ChatClient client : snapshot) {
                if (client.provider().equals(target.provider()) && client.model().equals(target.model())) {
                    client.stream(request, handle, callback);
                    return;
                }
            }
            log.warn("候选无对应客户端实例，按失败降级: {}/{}", target.provider(), target.model());
            callback.onError(new RemoteException("候选无对应客户端: " + target.provider() + "/" + target.model(),
                    BaseErrorCode.REMOTE_ERROR));
        };
    }
}
