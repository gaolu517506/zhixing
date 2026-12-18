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

/**
 * 流回调转发装饰器基类（装饰器模式）：五个事件默认原样转发给委托，
 * 子类按需覆写单个事件插入横切逻辑（首包缓冲、链路 span 等），不修改原有回调。
 */
public class ForwardingStreamCallback implements StreamCallback {

    /**
     * 事件委托目标。
     */
    protected final StreamCallback delegate;

    public ForwardingStreamCallback(StreamCallback delegate) {
        this.delegate = delegate;
    }

    @Override
    public void onOpen() {
        delegate.onOpen();
    }

    @Override
    public void onChunk(OpenAIStyleSseParser.Chunk chunk) {
        delegate.onChunk(chunk);
    }

    @Override
    public void onComplete() {
        delegate.onComplete();
    }

    @Override
    public void onCancelled() {
        delegate.onCancelled();
    }

    @Override
    public void onError(Throwable error) {
        delegate.onError(error);
    }
}
