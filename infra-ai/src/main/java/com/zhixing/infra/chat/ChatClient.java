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
 * 模型供应商对话客户端（五大扩展点之一，策略模式）：
 * 新增供应商 = 实现本接口注册为 Spring Bean + 配置候选列表，即可参与档位路由，零路由代码改动。
 *
 * <p>一个客户端实例绑定一个供应商端点 × 一个模型（候选粒度），流式为唯一调用形态；
 * 模板方法骨架见 {@link AbstractOpenAIStyleChatClient}，六家 OpenAI 兼容供应商均已覆盖。</p>
 */
public interface ChatClient {

    /**
     * 供应商标识（与 ai.providers 配置键一致：bailian/siliconflow/deepseek/zhipu/aihubmix/ollama）。
     */
    String provider();

    /**
     * 本实例绑定的模型名（候选配置 candidates[].model）。
     */
    String model();

    /**
     * 发起流式对话（阻塞式读循环——由调用方决定执行线程，长流场景经
     * {@link StreamAsyncExecutor} 异步化）。
     *
     * <p>收尾三规则保证 {@code callback} 恰好收到一个收尾事件：完成 / 取消 / 错误。</p>
     *
     * @param request 统一请求对象（messages/temperature/topP/topK/maxTokens）
     * @param handle 取消句柄（调用方创建；客户端注册底层连接中断动作）
     * @param callback 流式事件回调
     */
    void stream(ChatRequest request, StreamCancellationHandle handle, StreamCallback callback);
}
