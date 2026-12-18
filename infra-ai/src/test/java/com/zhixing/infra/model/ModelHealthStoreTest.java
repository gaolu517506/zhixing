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

import org.junit.jupiter.api.Test;

import com.zhixing.infra.model.ModelHealthStore.CircuitState;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ModelHealthStore 三态熔断迁移断言（config.md §5.2/§11）：
 * 连续失败达阈值熔断、冷却期拒绝、冷却期满惰性半开、半开独占探测、探测成功恢复/失败重开。
 */
class ModelHealthStoreTest {

    @Test
    void consecutiveFailuresBelowThresholdKeepClosed() {
        ModelHealthStore store = new ModelHealthStore(2, 100L);
        assertTrue(store.tryAcquire("a"));
        store.recordFailure("a");
        assertEquals(CircuitState.CLOSED, store.state("a"));
        assertEquals(1, store.consecutiveFailures("a"));
        assertTrue(store.tryAcquire("a"), "未达阈值不应熔断");
    }

    @Test
    void thresholdReachedOpensCircuit() {
        ModelHealthStore store = new ModelHealthStore(2, 200L);
        store.recordFailure("a");
        store.recordFailure("a");
        assertEquals(CircuitState.OPEN, store.state("a"));
        assertFalse(store.tryAcquire("a"), "冷却期内应拒绝尝试");
    }

    @Test
    void nonConsecutiveFailureDoesNotAccumulate() {
        ModelHealthStore store = new ModelHealthStore(2, 200L);
        store.recordFailure("a");
        store.recordSuccess("a");
        store.recordFailure("a");
        assertEquals(CircuitState.CLOSED, store.state("a"));
        assertEquals(1, store.consecutiveFailures("a"), "成功应清零连续失败计数");
    }

    @Test
    void coolingExpiredMigratesToHalfOpen() throws InterruptedException {
        ModelHealthStore store = new ModelHealthStore(2, 50L);
        store.recordFailure("a");
        store.recordFailure("a");
        assertEquals(CircuitState.OPEN, store.state("a"));
        Thread.sleep(80L);
        assertEquals(CircuitState.HALF_OPEN, store.state("a"), "冷却期满应惰性迁移半开");
        assertTrue(store.tryAcquire("a"), "半开应放行探测请求");
    }

    @Test
    void halfOpenAllowsSingleProbeAtATime() throws InterruptedException {
        ModelHealthStore store = new ModelHealthStore(2, 0L);
        store.recordFailure("a");
        store.recordFailure("a");
        Thread.sleep(10L); // 0 冷却近乎立即半开，短等消除时钟粒度
        assertTrue(store.tryAcquire("a"), "首个探测放行");
        assertFalse(store.tryAcquire("a"), "探测占用期间并发尝试应拒绝");
        assertTrue(store.tryAcquire("b"), "其他候选不受影响");
    }

    @Test
    void halfOpenProbeSuccessRecoversToClosed() throws InterruptedException {
        ModelHealthStore store = new ModelHealthStore(2, 0L);
        store.recordFailure("a");
        store.recordFailure("a");
        Thread.sleep(10L);
        assertTrue(store.tryAcquire("a"));
        store.recordSuccess("a");
        assertEquals(CircuitState.CLOSED, store.state("a"), "探测成功应恢复 CLOSED");
        assertEquals(0, store.consecutiveFailures("a"));
        assertTrue(store.tryAcquire("a"));
    }

    @Test
    void halfOpenProbeFailureReopensWithFreshCooldown() throws InterruptedException {
        ModelHealthStore store = new ModelHealthStore(2, 150L);
        store.recordFailure("a");
        store.recordFailure("a");
        Thread.sleep(200L);
        assertEquals(CircuitState.HALF_OPEN, store.state("a"));
        assertTrue(store.tryAcquire("a"));
        store.recordFailure("a");
        assertEquals(CircuitState.OPEN, store.state("a"), "半开探测失败应重新熔断");
        assertFalse(store.tryAcquire("a"), "新冷却期内应拒绝");
        Thread.sleep(200L);
        assertTrue(store.tryAcquire("a"), "新冷却期满再次放行探测");
    }
}
