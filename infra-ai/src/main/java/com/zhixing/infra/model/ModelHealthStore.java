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

import java.util.HashMap;
import java.util.Map;

/**
 * 模型候选健康状态存储（三态熔断器，config.md §11）：
 * 每个候选独立维护 CLOSED → OPEN → HALF_OPEN 状态——
 * 连续失败达 {@code ai.selection.failure-threshold}（默认 2）熔断 OPEN；
 * 冷却 {@code ai.selection.open-duration-ms}（默认 30000）后惰性迁移 HALF_OPEN 放行一发探测；
 * 探测成功恢复 CLOSED、失败重新 OPEN 冷却。
 *
 * <p>线程模型：store 级锁保护状态迁移（候选数小、迁移路径短，无热点风险）；
 * {@link #tryAcquire} 为路由执行的准入闸门——CLOSED 放行、OPEN 拒绝、HALF_OPEN CAS 独占
 * （同时候选只放行一个探测请求，其余按 OPEN 处理）。</p>
 */
public final class ModelHealthStore {

    /**
     * 熔断三态。
     */
    public enum CircuitState {
        /**
         * 正常放行。
         */
        CLOSED,
        /**
         * 熔断中（冷却期内拒绝一切尝试）。
         */
        OPEN,
        /**
         * 半开（冷却期满，放行一发探测）。
         */
        HALF_OPEN
    }

    private final int failureThreshold;

    private final long openDurationMs;

    private final Map<String, CandidateHealth> candidates = new HashMap<>();

    public ModelHealthStore(int failureThreshold, long openDurationMs) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("failure-threshold 必须 ≥ 1");
        }
        this.failureThreshold = failureThreshold;
        this.openDurationMs = openDurationMs;
    }

    /**
     * 路由准入：CLOSED 放行；OPEN 拒绝；冷却期满惰性迁移 HALF_OPEN 后 CAS 放行一发探测
     * （同时候选只允许一个探测请求）。
     *
     * @return true 表示本次尝试放行
     */
    public synchronized boolean tryAcquire(String candidateId) {
        CandidateHealth health = healthOf(candidateId);
        migrateIfCoolingExpired(health);
        switch (health.state) {
            case CLOSED:
                return true;
            case HALF_OPEN:
                if (health.probing) {
                    return false; // 探测占用中：并发尝试按不可用处理
                }
                health.probing = true;
                return true;
            case OPEN:
            default:
                return false;
        }
    }

    /**
     * 记一次失败（会话失败或探测失败）：CLOSED 态连续失败达阈值熔断 OPEN；
     * HALF_OPEN 态探测失败重新 OPEN 冷却（「失败继续熔断」）。
     */
    public synchronized void recordFailure(String candidateId) {
        CandidateHealth health = healthOf(candidateId);
        health.probing = false;
        if (health.state == CircuitState.OPEN) {
            return; // 冷却中的记账（并发窗口）不重复计数
        }
        health.consecutiveFailures++;
        if (health.state == CircuitState.HALF_OPEN || health.consecutiveFailures >= failureThreshold) {
            open(health);
        }
    }

    /**
     * 记一次成功（会话正常完成或探测成功）：任意态恢复 CLOSED、连续失败清零（「探测成功恢复」）。
     */
    public synchronized void recordSuccess(String candidateId) {
        CandidateHealth health = healthOf(candidateId);
        health.probing = false;
        health.state = CircuitState.CLOSED;
        health.consecutiveFailures = 0;
        health.openUntil = 0L;
    }

    /**
     * 状态读视图（惰性迁移：冷却期满的 OPEN 在读取时迁移为 HALF_OPEN）。
     */
    public synchronized CircuitState state(String candidateId) {
        CandidateHealth health = healthOf(candidateId);
        migrateIfCoolingExpired(health);
        return health.state;
    }

    /**
     * 候选当前连续失败计数（观测用）。
     */
    public synchronized int consecutiveFailures(String candidateId) {
        return healthOf(candidateId).consecutiveFailures;
    }

    private CandidateHealth healthOf(String candidateId) {
        return candidates.computeIfAbsent(candidateId, k -> new CandidateHealth());
    }

    private void migrateIfCoolingExpired(CandidateHealth health) {
        if (health.state == CircuitState.OPEN && System.currentTimeMillis() >= health.openUntil) {
            health.state = CircuitState.HALF_OPEN;
            health.probing = false;
        }
    }

    private void open(CandidateHealth health) {
        health.state = CircuitState.OPEN;
        health.openUntil = System.currentTimeMillis() + openDurationMs;
        health.probing = false;
    }

    /**
     * 单候选健康档案（仅锁内访问）。
     */
    private static final class CandidateHealth {

        private CircuitState state = CircuitState.CLOSED;

        private int consecutiveFailures;

        private long openUntil;

        private boolean probing;
    }
}
