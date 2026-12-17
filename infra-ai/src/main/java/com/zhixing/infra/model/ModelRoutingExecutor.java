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
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;

import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.chat.ForwardingStreamCallback;
import com.zhixing.infra.chat.LlmFirstPacketProbe;
import com.zhixing.infra.chat.ProbeStreamBridge;
import com.zhixing.infra.chat.StreamCancellationHandle;
import com.zhixing.infra.chat.StreamCancellationHandles;
import com.zhixing.infra.chat.StreamCallback;

/**
 * 模型路由执行器：优先级降级链编排（config.md §11 多模型路由语义的实现本体）。
 *
 * <p>按 {@link ModelSelector} 产出的候选序逐一尝试——每候选经 {@link ModelHealthStore#tryAcquire}
 * 准入（CLOSED 放行 / HALF_OPEN 独占探测），流任务提交 {@code probeExecutor}，
 * 编排线程以档位超时（fast/standard/deep：5s/30s/120s）等待首包决策
 * {@link LlmFirstPacketProbe#awaitDecision}：首包活 → 流经 {@link ProbeStreamBridge} 直通用户端
 * （缓冲事件一次性放出，业务无感知切换），编排即返回；首包前死/超时 → 打断候选、记失败、切下一候选。
 * 候选耗尽以恰好一次 onError 收尾。</p>
 *
 * <p>收尾恰好一守卫：编排侧 settled 只在「耗尽/路由中取消」路径收尾；成功候选的会话收尾
 * 由候选流线程直通用户回调，两路互斥不重复。健康记账挂接在降级感知包装回调——
 * 首包前失败吸收不透传（用户端零脏数据），活跃会话完成记 success / 活跃会话失败记 failure。</p>
 */
public final class ModelRoutingExecutor {

    private static final long DEFAULT_TIER_TIMEOUT_MS = 30_000L;

    private final ModelSelector selector;

    private final ModelHealthStore healthStore;

    private final ModelCaller caller;

    /**
     * 档位 → 首包等待超时毫秒（config ai.chat.tiers.*.timeout-ms）。
     */
    private final Map<String, Long> tierTimeoutMs;

    /**
     * 候选流任务执行线程（生产为 TtlExecutors 包装的模型流式输出池）。
     */
    private final Executor probeExecutor;

    public ModelRoutingExecutor(ModelSelector selector, ModelHealthStore healthStore, ModelCaller caller,
            Map<String, Long> tierTimeoutMs, Executor probeExecutor) {
        this.selector = Objects.requireNonNull(selector, "selector");
        this.healthStore = Objects.requireNonNull(healthStore, "healthStore");
        this.caller = Objects.requireNonNull(caller, "caller");
        this.tierTimeoutMs = Map.copyOf(tierTimeoutMs);
        this.probeExecutor = Objects.requireNonNull(probeExecutor, "probeExecutor");
    }

    /**
     * 按档位执行降级链路由。
     *
     * @param tier 档位名（fast/standard/deep）
     * @param request 统一请求对象
     * @param routeHandle 本次路由的取消句柄（用户侧取消入口；编排器挂接活跃候选打断）
     * @param callback 用户侧流回调（收尾三规则恰好其一由编排器与成功候选流共同保证）
     */
    public void route(String tier, ChatRequest request, StreamCancellationHandle routeHandle, StreamCallback callback) {
        AtomicBoolean settled = new AtomicBoolean(false);
        List<ModelTarget> orderedCandidates = selector.select(tier);
        long timeoutMs = tierTimeoutMs.getOrDefault(tier, DEFAULT_TIER_TIMEOUT_MS);

        for (ModelTarget target : orderedCandidates) {
            if (routeHandle.isCancelled()) {
                settle(settled, callback::onCancelled);
                return;
            }
            if (!healthStore.tryAcquire(target.id())) {
                continue; // OPEN 冷却中或半开探测被并发占用：跳过该候选
            }
            LlmFirstPacketProbe probe = new LlmFirstPacketProbe();
            StreamCallback degradingCallback = new DegradingCallback(callback, probe, target);
            ProbeStreamBridge bridge = new ProbeStreamBridge(degradingCallback, probe);
            StreamCancellationHandle candidateHandle = StreamCancellationHandles.create();
            // 用户取消传播：routeHandle 取消时打断当前（及历史已结束、幂等无害的）候选流
            routeHandle.onCancel(candidateHandle::cancel);
            probeExecutor.execute(() -> caller.call(target, request, candidateHandle, bridge));
            boolean alive;
            try {
                alive = probe.awaitDecision(timeoutMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                candidateHandle.cancel();
                healthStore.recordFailure(target.id());
                settle(settled, () -> callback.onError(
                        new RemoteException("路由等待被中断", e, BaseErrorCode.REMOTE_ERROR)));
                return;
            }
            if (alive) {
                // 首包活：缓冲事件已一次性放出，后续流直通用户端，业务无感知切换——编排即结束
                return;
            }
            // 首包前失败或超时：打断候选（超时路径；错误路径候选已死，cancel 幂等无害）、记失败、降级
            candidateHandle.cancel();
            healthStore.recordFailure(target.id());
        }
        RemoteException exhausted = new RemoteException("档位 " + tier + " 全部候选不可用",
                BaseErrorCode.REMOTE_ERROR);
        settle(settled, () -> callback.onError(exhausted));
    }

    /**
     * 编排侧收尾恰好一次守卫（成功候选路径不走此方法，由候选流线程直通收尾）。
     */
    private void settle(AtomicBoolean settled, Runnable tail) {
        if (!settled.compareAndSet(false, true)) {
            return;
        }
        tail.run();
    }

    /**
     * 降级感知包装回调：首包前失败/取消事件被吸收（不透传用户端——降级由编排器统一决策，
     * 用户端只见最终一次收尾），活跃会话收尾直通并挂接健康记账。
     */
    private final class DegradingCallback extends ForwardingStreamCallback {

        private final LlmFirstPacketProbe probe;

        private final ModelTarget target;

        private DegradingCallback(StreamCallback delegate, LlmFirstPacketProbe probe, ModelTarget target) {
            super(delegate);
            this.probe = probe;
            this.target = target;
        }

        @Override
        public void onComplete() {
            healthStore.recordSuccess(target.id());
            delegate.onComplete();
        }

        @Override
        public void onError(Throwable error) {
            if (probe.isAlive()) {
                // 活跃会话中途失败：记账后如实透传（收尾规则③）
                healthStore.recordFailure(target.id());
                delegate.onError(error);
            }
            // 首包前失败：吸收——降级切换由编排器统一收尾，用户端不见中间候选的错误事件
        }

        @Override
        public void onCancelled() {
            if (probe.isAlive()) {
                // 用户取消活跃流：如实透传（收尾规则②）
                delegate.onCancelled();
            }
            // 首包前取消（探测超时打断路径）：吸收
        }
    }
}
