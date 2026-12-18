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

import com.zhixing.framework.trace.RagStreamTraceSupport;

/**
 * 链路 span 装饰回调：把流收尾三规则映射到 framework Trace 的 stream 节点收尾——
 * 正常完成 → finishSuccess，异常 → finishError，取消 → finishCancelledIfRunning。
 * span 本体经 {@link RagStreamTraceSupport#beginStreamNode(String, String)} 由上层开节点并 detach 后传入，
 * finish 由流读取线程（异步侧）触发。
 */
public class StreamSpanCallback extends ForwardingStreamCallback {

    /**
     * stream 节点 span（framework Trace，CAS 幂等收尾）。
     */
    private final RagStreamTraceSupport.StreamSpan span;

    public StreamSpanCallback(StreamCallback delegate, RagStreamTraceSupport.StreamSpan span) {
        super(delegate);
        this.span = span;
    }

    @Override
    public void onComplete() {
        span.finishSuccess();
        delegate.onComplete();
    }

    @Override
    public void onCancelled() {
        span.finishCancelledIfRunning();
        delegate.onCancelled();
    }

    @Override
    public void onError(Throwable error) {
        span.finishError(error);
        delegate.onError(error);
    }
}
