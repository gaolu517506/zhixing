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
 * 流取消句柄：调用方据此取消一次流式对话，客户端读循环据此感知取消并收尾。
 *
 * <p>契约：{@link #cancel()} 幂等（CAS 语义，重复取消返回 false 且无副作用）；
 * 取消发生后流读取线程以 {@link StreamCallback#onCancelled()} 收尾（收尾三规则②）。</p>
 */
public interface StreamCancellationHandle {

    /**
     * 是否已取消。
     */
    boolean isCancelled();

    /**
     * 请求取消：幂等，仅在首次调用时生效并触发已注册的取消动作。
     *
     * @return true 表示由本次调用生效；false 表示此前已取消
     */
    boolean cancel();

    /**
     * 注册取消动作：取消生效瞬间执行（含已取消后注册的立即补执行）。
     * 客户端以此挂接底层连接中断（如 OkHttp {@code call.cancel()}），保证阻塞读被即时打断。
     *
     * @param action 取消动作，不为 null；实现须容忍动作自身异常
     */
    void onCancel(Runnable action);
}
