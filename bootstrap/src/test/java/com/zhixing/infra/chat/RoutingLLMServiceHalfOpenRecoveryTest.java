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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.chat.OpenAIStyleSseParser.Chunk;
import com.zhixing.infra.model.ModelCaller;
import com.zhixing.infra.model.ModelHealthStore;
import com.zhixing.infra.model.ModelRoutingExecutor;
import com.zhixing.infra.model.ModelSelector;
import com.zhixing.infra.model.ModelTarget;
import com.zhixing.infra.model.ModelHealthStore.CircuitState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RoutingLLMService 半开恢复端到端（车道例外：bootstrap 侧集成视角，IA-3 点名测试）——
 * 真实组件组装（RoutingLLMService + ModelRoutingExecutor + ModelSelector + ModelHealthStore +
 * ProbeStreamBridge 首包缓冲），打桩 ModelCaller 按脚本控制候选 a 失败/恢复时序：
 * 断言三态熔断轨迹 CLOSED→OPEN→HALF_OPEN→CLOSED 与「主力挂业务无感」——降级期间用户端
 * 只见次选完整正确流，探测成功后主力自动回归。
 */
class RoutingLLMServiceHalfOpenRecoveryTest {

    private static final ChatRequest REQUEST = ChatRequest.builder()
            .messages(List.of(ChatMessage.user("你好"))).build();

    /**
     * 事件收集回调。
     */
    private static final class RecordingCallback implements StreamCallback {

        private final List<Object> events = new ArrayList<>();

        @Override
        public void onOpen() {
            events.add("open");
        }

        @Override
        public void onChunk(Chunk chunk) {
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
     * 同步执行器：路由编排与候选流在同一线程串行（测试无并发噪声）。
     */
    private static final StreamAsyncExecutor SYNC = Runnable::run;

    private static Chunk chunkOf(String text) {
        return OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"delta\":{\"content\":\"" + text + "\"}}]}");
    }

    @Test
    void halfOpenRecoveryLifecycleWithBusinessTransparency() throws InterruptedException {
        // 阈值 1（失败即熔断）+ 100ms 冷却（真实 OPEN 态可观测）；候选 a=主力 b=次选
        ModelHealthStore health = new ModelHealthStore(1, 100L);
        List<String> calls = new ArrayList<>();
        AtomicInteger aCalls = new AtomicInteger();
        // 恢复开关：主力 a 前 2 次失败，第 3 次起恢复（模拟运维修复/限流解除）
        AtomicReference<Boolean> aRecovered = new AtomicReference<>(false);
        ModelCaller caller = (t, req, handle, callback) -> {
            calls.add(t.id());
            if ("a".equals(t.id())) {
                if (Boolean.TRUE.equals(aRecovered.get())) {
                    callback.onOpen();
                    callback.onChunk(chunkOf("A-恢复流"));
                    callback.onComplete();
                } else {
                    callback.onError(new RemoteException("a 失败#" + aCalls.incrementAndGet()));
                }
                return;
            }
            callback.onOpen();
            callback.onChunk(chunkOf("B-次选流"));
            callback.onComplete();
        };
        ModelSelector selector = new ModelSelector(
                Map.of("standard", List.of("a", "b")),
                Map.of("a", new ModelTarget("a", "bailian", "m-a"),
                        "b", new ModelTarget("b", "deepseek", "m-b")),
                health);
        ModelRoutingExecutor routingExecutor = new ModelRoutingExecutor(
                selector, health, caller, Map.of("standard", 5000L), SYNC);
        RoutingLLMService service = new RoutingLLMService(
                routingExecutor, SYNC, "standard", "deep");

        // ---- 第 1 次：主力 a 失败熔断（CLOSED→OPEN），次选 b 无感兜底 ----
        RecordingCallback first = new RecordingCallback();
        assertNotNull(service.stream(REQUEST, first));
        assertEquals(List.of("a", "b"), calls.subList(0, 2), "降级顺序：a 失败切 b");
        assertEquals(List.of("open", "chunk", "complete"), kinds(first), "用户端只见 b 的完整流（首包缓冲桥，无脏数据）");
        assertEquals("B-次选流", ((Chunk) first.events.get(1)).getContentDelta());
        assertEquals(CircuitState.OPEN, health.state("a"), "失败达阈值应熔断 OPEN");
        assertEquals(1, health.consecutiveFailures("a"));

        // ---- 冷却期满：OPEN→HALF_OPEN；第 2 次：半开探测失败，重新 OPEN，b 再兜底 ----
        Thread.sleep(150L);
        assertEquals(CircuitState.HALF_OPEN, health.state("a"), "冷却期满应半开");
        RecordingCallback second = new RecordingCallback();
        service.stream(REQUEST, second);
        assertEquals(List.of("a", "b"), calls.subList(2, 4), "半开候选仍按优先级先探测");
        assertEquals(List.of("open", "chunk", "complete"), kinds(second), "探测失败期用户端依旧无感");
        assertEquals("B-次选流", ((Chunk) second.events.get(1)).getContentDelta());
        assertEquals(CircuitState.OPEN, health.state("a"), "半开探测失败应重新熔断 OPEN");

        // ---- 再次冷却期满：第 3 次：半开探测成功 → CLOSED，主力自动回归 ----
        Thread.sleep(150L);
        aRecovered.set(true);
        RecordingCallback third = new RecordingCallback();
        service.stream(REQUEST, third);
        assertEquals("a", calls.get(4), "半开探测应打给主力候选");
        assertEquals(List.of("open", "chunk", "complete"), kinds(third));
        assertEquals("A-恢复流", ((Chunk) third.events.get(1)).getContentDelta(), "探测成功放行主力流");
        assertEquals(CircuitState.CLOSED, health.state("a"), "探测成功应恢复 CLOSED");
        assertEquals(0, health.consecutiveFailures("a"));

        // ---- 第 4 次：主力完全恢复，直通成功 ----
        RecordingCallback fourth = new RecordingCallback();
        service.stream(REQUEST, fourth);
        assertEquals("a", calls.get(5), "恢复后主力直通");
        assertEquals(List.of("open", "chunk", "complete"), kinds(fourth));
        assertEquals("A-恢复流", ((Chunk) fourth.events.get(1)).getContentDelta());
    }

    private static List<String> kinds(RecordingCallback callback) {
        return callback.events.stream().map(event -> {
            if (event instanceof String s) {
                return s;
            }
            return event instanceof Throwable ? "error" : "chunk";
        }).toList();
    }
}
