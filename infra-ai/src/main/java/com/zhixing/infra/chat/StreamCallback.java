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
 * 模型流式输出回调（观察者模式）：流式事件向调用方的异步通知。
 *
 * <p>事件顺序契约：{@link #onOpen()} 至多一次且先于一切增量；{@link #onChunk(OpenAIStyleSseParser.Chunk)}
 * 零到多次按流序到达；收尾事件恰好其一——
 * <b>收尾三规则</b>：①{@link #onComplete()} 流正常读完（{@code [DONE]} 或 EOF）；
 * ②{@link #onCancelled()} 调用方取消；③{@link #onError(Throwable)} 异常终局。
 * 全部回调由流读取线程串行触发，实现方无需自行加锁。</p>
 */
public interface StreamCallback {

    /**
     * 流已建立（HTTP 2xx 且响应体可读），先于一切增量。
     */
    void onOpen();

    /**
     * 一条结构化增量（EMPTY/DONE 已被读循环过滤，此处恒为有效载荷）。
     *
     * @param chunk 解析产物，不为 null
     */
    void onChunk(OpenAIStyleSseParser.Chunk chunk);

    /**
     * 收尾规则①：流正常读完（读到 [DONE] 或响应体 EOF）。
     */
    void onComplete();

    /**
     * 收尾规则②：调用方经 {@link StreamCancellationHandle#cancel()} 取消。
     */
    void onCancelled();

    /**
     * 收尾规则③：异常终局（HTTP 非 2xx、IO 故障、回调链异常）。
     *
     * @param error 失败原因，不为 null
     */
    void onError(Throwable error);
}
