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
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 探测流桥接装饰器：首包探测阶段缓冲全部事件，首包确认存活后一次性放出正确流——
 * 模型路由降级切换时用户端不会收到半截脏数据（sse-protocol.md §7 第 9 条的缓冲侧）。
 *
 * <p>事件流转：首包前 {@code onOpen/onChunk} 全部入缓冲；首个非空增量到达即
 * {@link LlmFirstPacketProbe#markAlive()} 并 flush（缓冲事件按到达序重放，此后直通）。
 * 首包前 {@code onError} 则 {@link LlmFirstPacketProbe#markDead(Throwable)} 并原样转发——
 * 缓冲直接丢弃（路由层将切次选重建流，旧流残片不得下放）；首包确认后的收尾事件
 * 先 flush 再转发，保证用户端事件序列完整。</p>
 */
public class ProbeStreamBridge extends ForwardingStreamCallback {

    /**
     * 首包探活判定器（路由层共享，据此等待决策与降级）。
     */
    private final LlmFirstPacketProbe probe;

    /**
     * 首包确认前缓冲的事件重放动作（onOpen/onChunk，按到达序）。
     */
    private final List<Runnable> bufferedEvents = new ArrayList<>();

    /**
     * 是否已放行（CAS 幂等，flush 只执行一次）。
     */
    private final AtomicBoolean released = new AtomicBoolean(false);

    public ProbeStreamBridge(StreamCallback delegate, LlmFirstPacketProbe probe) {
        super(delegate);
        this.probe = probe;
    }

    @Override
    public void onOpen() {
        synchronized (this) {
            if (released.get()) {
                super.onOpen();
                return;
            }
            bufferedEvents.add(super::onOpen);
        }
    }

    @Override
    public void onChunk(OpenAIStyleSseParser.Chunk chunk) {
        synchronized (this) {
            if (released.get()) {
                super.onChunk(chunk);
                return;
            }
            bufferedEvents.add(() -> super.onChunk(chunk));
            probe.markAlive();
            flush();
        }
    }

    @Override
    public void onComplete() {
        synchronized (this) {
            if (!released.get()) {
                // 未收到任何增量即 EOF：连接成功但空流，按存活收尾（空回答而非路由失败）
                probe.markAlive();
                flush();
            }
        }
        delegate.onComplete();
    }

    @Override
    public void onCancelled() {
        synchronized (this) {
            if (!released.get()) {
                // 首包前取消：缓冲丢弃（取消语义无残片下放），探活按死亡收敛防路由层悬挂
                probe.markDead(null);
            }
        }
        delegate.onCancelled();
    }

    @Override
    public void onError(Throwable error) {
        synchronized (this) {
            if (!released.get()) {
                probe.markDead(error);
                // 缓冲不 flush：降级切换后重建流，旧流残片不得下放用户端
            }
        }
        delegate.onError(error);
    }

    /**
     * 首包确认后一次性放出缓冲事件（含触发本 flush 的首包），CAS 幂等。
     * 须在 synchronized(this) 内调用。
     */
    private void flush() {
        if (!released.compareAndSet(false, true)) {
            return;
        }
        List<Runnable> replay = new ArrayList<>(bufferedEvents);
        bufferedEvents.clear();
        for (Runnable event : replay) {
            event.run();
        }
    }
}
