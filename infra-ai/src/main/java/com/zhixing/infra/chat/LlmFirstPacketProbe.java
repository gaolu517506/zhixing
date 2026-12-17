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

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import lombok.Getter;

/**
 * LLM 首包探活判定器：一次流式调用的首包（首个有效增量）是否在允许窗口内到达。
 *
 * <p>探活语义：首包到达即「活」；首包前失败（HTTP 非 2xx / IO 故障 / 探测超时）即「死」。
 * 判定一次性收敛——首个 mark* 调用胜出，此后状态不再翻转。
 * 路由层在发起候选流时持本判定器等待决策（{@link #awaitDecision(long)}），
 * 死亡即触发降级切换下一候选（sse-protocol.md §7 第 9 条模型切换无感语义的探活侧）。</p>
 */
public final class LlmFirstPacketProbe {

    private final CountDownLatch decided = new CountDownLatch(1);

    private final AtomicBoolean decidedOnce = new AtomicBoolean(false);

    /**
     * 首包是否到达（判定收敛后有效）。
     */
    @Getter
    private volatile boolean alive;

    /**
     * 首包前失败原因（死亡判定时记录；存活判定恒为 null）。
     */
    @Getter
    private volatile Throwable failureCause;

    /**
     * 标记首包到达（首个 mark* 胜出）。
     */
    public void markAlive() {
        if (decidedOnce.compareAndSet(false, true)) {
            this.alive = true;
            decided.countDown();
        }
    }

    /**
     * 标记首包前失败（首个 mark* 胜出）。
     *
     * @param cause 失败原因（可为 null，如纯超时）
     */
    public void markDead(Throwable cause) {
        if (decidedOnce.compareAndSet(false, true)) {
            this.failureCause = cause;
            decided.countDown();
        }
    }

    /**
     * 判定是否已收敛（存活或死亡其一）。
     */
    public boolean isDecided() {
        return decided.getCount() == 0;
    }

    /**
     * 等待判定收敛。
     *
     * @param timeoutMs 最长等待毫秒
     * @return true 表示存活；false 表示死亡或等待超时（未收敛亦按死亡语义返回，路由层据此降级）
     * @throws InterruptedException 等待线程被中断
     */
    public boolean awaitDecision(long timeoutMs) throws InterruptedException {
        decided.await(timeoutMs, TimeUnit.MILLISECONDS);
        return alive;
    }
}
