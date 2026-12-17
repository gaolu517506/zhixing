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

import com.zhixing.framework.convention.ChatRequest;

import lombok.extern.slf4j.Slf4j;

/**
 * 模型路由对话服务：{@link LLMService} 的候选路由实现位。
 *
 * <p><b>IA-1 骨架定位</b>：类与接缝已就位——注入全部 {@link ChatClient} 候选与流式异步执行器，
 * 取消句柄语义、收尾三规则、探活缓冲接缝（{@link ProbeStreamBridge} / {@link LlmFirstPacketProbe}）
 * 均已备齐；<b>档位路由 / 候选降级 / 首包探活编排 / 熔断（CLOSED→OPEN→HALF_OPEN）逻辑归 IA-3</b>，
 * 当前为直通实现：首候选在 {@link StreamAsyncExecutor} 上发起流，失败经收尾规则③透传。</p>
 */
@Slf4j
public class RoutingLLMService implements LLMService {

    /**
     * 全部候选客户端（Spring 自动发现注入；IA-3 接管后按档位候选表调度）。
     */
    private final List<ChatClient> clients;

    /**
     * 模型流式输出异步执行器（TtlExecutors 包装，上下文跨线程不丢）。
     */
    private final StreamAsyncExecutor executor;

    public RoutingLLMService(List<ChatClient> clients, StreamAsyncExecutor executor) {
        this.clients = List.copyOf(clients);
        this.executor = executor;
    }

    /**
     * 骨架直通实现：异步发起首候选流；IA-3 接管后替换为
     * 档位选择 → ProbeStreamBridge 首包探测 → 失败降级次选 → 熔断记账的完整编排。
     */
    @Override
    public StreamCancellationHandle stream(ChatRequest request, StreamCallback callback) {
        StreamCancellationHandle handle = StreamCancellationHandles.create();
        executor.execute(() -> {
            if (clients.isEmpty()) {
                callback.onError(new IllegalStateException("无可用模型候选客户端"));
                return;
            }
            // 直通首候选；候选顺序调度、探活降级、熔断记账归 IA-3（#14）
            clients.get(0).stream(request, handle, callback);
        });
        return handle;
    }
}
