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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.chat.OpenAIStyleSseParser;
import com.zhixing.infra.chat.StreamCallback;
import com.zhixing.infra.chat.StreamCancellationHandle;
import com.zhixing.infra.chat.StreamCancellationHandles;
import com.zhixing.infra.model.ModelHealthStore.CircuitState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 模型路由执行器降级链断言：首包失败降级顺序、候选耗尽恰好一次 onError、
 * 探测超时切换、路由取消、活跃会话失败记账。
 */
class ModelRoutingExecutorTest {

    private static final ChatRequest REQUEST = ChatRequest.builder()
            .messages(List.of(ChatMessage.user("你好"))).build();

    /**
     * 事件收集回调（路由端到端断言数据源）。
     */
    private static final class RecordingCallback implements StreamCallback {

        private final List<Object> events = new ArrayList<>();

        @Override
        public void onOpen() {
            events.add("open");
        }

        @Override
        public void onChunk(OpenAIStyleSseParser.Chunk chunk) {
            events.add(chunk);
        }

        @Override
        public void onComplete() {
            events.add("complete");
        }

        @Override
        public void onCancelled() {
            events.add("cancelled");
        }

        @Override
        public void onError(Throwable error) {
            events.add(error);
        }
    }

    /**
     * 同步替身执行器（路由线程内直接执行，消除并发）。
     */
    private static final Executor SYNC = Runnable::run;

    /**
     * 每任务独立守护线程（超时/取消场景需要真并发）。
     */
    private static final Executor DAEMON = task -> {
        Thread thread = new Thread(task);
        thread.setDaemon(true);
        thread.start();
    };

    private static ModelTarget target(String id) {
        return new ModelTarget(id, "bailian", "model-" + id);
    }

    /**
     * 组装降级链：tier=standard 按给定候选 id 顺序。
     */
    private static ModelRoutingExecutor executor(ModelHealthStore health, List<String> order,
            ModelCaller caller, Map<String, Long> timeouts, Executor probeExecutor) {
        Map<String, ModelTarget> candidates = new java.util.HashMap<>();
        order.forEach(id -> candidates.put(id, target(id)));
        ModelSelector selector = new ModelSelector(Map.of("standard", order), candidates, health);
        return new ModelRoutingExecutor(selector, health, caller, timeouts, probeExecutor);
    }

    @Test
    void failoverToNextCandidateOnFirstPacketFailure() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        List<String> calls = new ArrayList<>();
        // 候选 a 首包前立即失败（死供应商形态），b 正常出完整流
        ModelCaller caller = (t, req, h, cb) -> {
            calls.add(t.id());
            if ("a".equals(t.id())) {
                cb.onError(new RemoteException("a 不可用"));
                return;
            }
            cb.onOpen();
            cb.onChunk(OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"content\":\"B答案\"}}]}"));
            cb.onComplete();
        };
        ModelRoutingExecutor executor = executor(health, List.of("a", "b"), caller, Map.of("standard", 5000L), SYNC);
        RecordingCallback callback = new RecordingCallback();
        executor.route("standard", REQUEST, StreamCancellationHandles.create(), callback);

        assertEquals(List.of("a", "b"), calls, "降级顺序应按候选优先级");
        assertEquals(3, callback.events.size(), "用户端只见最终成功流（中间候选事件被吸收），收尾恰好其一");
        assertEquals("open", callback.events.get(0));
        assertEquals("B答案", ((OpenAIStyleSseParser.Chunk) callback.events.get(1)).getContentDelta());
        assertEquals("complete", callback.events.get(2));
        assertEquals(1, health.consecutiveFailures("a"));
        assertEquals(CircuitState.CLOSED, health.state("b"));
    }

    @Test
    void exhaustedCandidatesTerminateAsSingleOnError() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        ModelCaller caller = (t, req, h, cb) -> cb.onError(new RemoteException(t.id() + " 失败"));
        ModelRoutingExecutor executor = executor(health, List.of("a", "b"), caller,
                Map.of("standard", 100L), SYNC);
        RecordingCallback callback = new RecordingCallback();
        executor.route("standard", REQUEST, StreamCancellationHandles.create(), callback);

        assertEquals(1, callback.events.size(), "候选耗尽：恰好一次 onError");
        RemoteException error = (RemoteException) callback.events.get(0);
        assertTrue(error.getMessage().contains("全部候选不可用"));
        assertEquals(1, health.consecutiveFailures("a"));
        assertEquals(1, health.consecutiveFailures("b"));
    }

    @Test
    void probeTimeoutSwitchesToNextCandidate() throws Exception {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        List<String> calls = new ArrayList<>();
        AtomicReference<StreamCancellationHandle> firstHandle = new AtomicReference<>();
        CountDownLatch aInterrupted = new CountDownLatch(1);
        ModelCaller caller = (t, req, h, cb) -> {
            calls.add(t.id());
            if ("a".equals(t.id())) {
                firstHandle.set(h);
                // 挂起直到被降级切换打断（模拟首包迟迟不来的慢供应商）
                h.onCancel(aInterrupted::countDown);
                try {
                    aInterrupted.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
            cb.onOpen();
            cb.onChunk(OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"content\":\"B\"}}]}"));
            cb.onComplete();
        };
        ModelRoutingExecutor executor = executor(health, List.of("a", "b"), caller,
                Map.of("standard", 80L), DAEMON);
        RecordingCallback callback = new RecordingCallback();
        executor.route("standard", REQUEST, StreamCancellationHandles.create(), callback);

        assertTrue(aInterrupted.await(2, TimeUnit.SECONDS), "超时候选应被打断");
        assertEquals(List.of("a", "b"), calls);
        assertEquals("complete", callback.events.get(callback.events.size() - 1));
        assertEquals(1, health.consecutiveFailures("a"), "探测超时应记失败");
    }

    @Test
    void cancelledRouteTerminatesAsOnCancelled() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        ModelRoutingExecutor executor = executor(health, List.of("a"),
                (t, req, h, cb) -> cb.onOpen(), Map.of("standard", 5000L), SYNC);
        StreamCancellationHandle handle = StreamCancellationHandles.create();
        handle.cancel();
        RecordingCallback callback = new RecordingCallback();
        executor.route("standard", REQUEST, handle, callback);
        assertEquals(List.of("cancelled"), callback.events, "路由中取消：恰好一次 onCancelled");
    }

    @Test
    void activeSessionFailureRecordsHealthAndPropagates() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        ModelCaller caller = (t, req, h, cb) -> {
            // 首包活（alive）后会话中途失败：记账 + 如实透传
            cb.onOpen();
            cb.onChunk(OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"content\":\"半截\"}}]}"));
            cb.onError(new RemoteException("中途断流"));
        };
        ModelRoutingExecutor executor = executor(health, List.of("a"), caller,
                Map.of("standard", 5000L), SYNC);
        RecordingCallback callback = new RecordingCallback();
        executor.route("standard", REQUEST, StreamCancellationHandles.create(), callback);

        assertEquals("error", lastEventKind(callback));
        assertEquals(1, health.consecutiveFailures("a"), "活跃会话失败应记健康账");
    }

    @Test
    void unknownTierIsRejected() {
        ModelHealthStore health = new ModelHealthStore(2, 200L);
        ModelRoutingExecutor executor = executor(health, List.of("a"),
                (t, req, h, cb) -> cb.onOpen(), Map.of("standard", 5000L), SYNC);
        RecordingCallback callback = new RecordingCallback();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> executor.route("fast", REQUEST, StreamCancellationHandles.create(), callback));
    }

    private static String lastEventKind(RecordingCallback callback) {
        Object last = callback.events.get(callback.events.size() - 1);
        if (last instanceof String s) {
            return s;
        }
        return last instanceof Throwable ? "error" : "chunk";
    }
}
