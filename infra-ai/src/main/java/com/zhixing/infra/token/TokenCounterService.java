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

package com.zhixing.infra.token;

/**
 * token 计数服务门面：会话记忆预算（保留最近 N 轮/摘要触发阈值）与上下文长度
 * 控制的计量入口——启发式实现零外部依赖，误差容忍（预算控制用途，非计费口径）。
 */
public interface TokenCounterService {

    /**
     * 估算文本 token 数（非负；空/blank 文本为 0）。
     */
    int countTokens(String text);
}
