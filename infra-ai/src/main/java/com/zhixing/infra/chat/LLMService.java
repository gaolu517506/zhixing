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

import com.zhixing.framework.convention.ChatRequest;

/**
 * LLM 流式对话服务门面：RAG 上层唯一依赖的对话入口——
 * 档位路由、候选降级、首包探活、熔断均收敛在本接口实现之后，上层零感知。
 *
 * <p>调用即异步：方法立即返回取消句柄，流事件经 {@link StreamCallback} 通知
 * （收尾三规则恰好其一）；调用方对返回句柄 {@link StreamCancellationHandle#cancel()}
 * 即实现用户侧取消（收尾规则②）。</p>
 */
public interface LLMService {

    /**
     * 发起一次流式对话。
     *
     * @param request 统一请求对象
     * @param callback 流式事件回调（实现方保证回调串行、收尾恰好其一）
     * @return 取消句柄——调用方据此取消本次流
     */
    StreamCancellationHandle stream(ChatRequest request, StreamCallback callback);
}
