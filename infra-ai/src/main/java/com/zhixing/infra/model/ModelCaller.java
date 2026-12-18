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

import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.infra.chat.StreamCallback;
import com.zhixing.infra.chat.StreamCancellationHandle;

/**
 * 模型调用抽象（可替换执行点）：路由编排器经本接口对候选发起一次流式调用——
 * 生产装配把 target.provider 映射到具体 {@code ChatClient}；测试以替身注入可控失败/成功时序，
 * 不触真实网络。
 */
@FunctionalInterface
public interface ModelCaller {

    /**
     * 对候选发起一次流式对话（阻塞式读循环——调用方决定执行线程）。
     *
     * @param target 候选目标
     * @param request 统一请求对象
     * @param handle 本次调用的取消句柄（路由层降级切换时经此打断）
     * @param callback 流事件回调（通常为探测缓冲装饰回调）
     */
    void call(ModelTarget target, ChatRequest request, StreamCancellationHandle handle, StreamCallback callback);
}
