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

import java.util.concurrent.Executor;

/**
 * 模型流式输出异步执行器（并发模型契约 8 独立线程池之「模型流式输出」池）。
 *
 * <p>负载特征：SSE 长流式回调，任务存活时长 = 整段回答生成时长（秒级到分钟级），
 * 线程数按并发对话上限配置、队列容量小（长任务排队无意义）；
 * 拒绝策略 {@code CallerRunsPolicy}——池满时回落调用线程同步执行读循环，宁可占用入口线程也不丢流。</p>
 *
 * <p>装配要求：实现 Bean 须经 {@code TtlExecutors} 包装，保证 {@code UserContext} 与
 * Trace 上下文在流读取线程不丢失（structure.md §7 并发模型契约）。</p>
 */
public interface StreamAsyncExecutor extends Executor {
}
