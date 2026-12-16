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

package com.zhixing.framework.convention;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 统一大模型请求对象。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatRequest {

    /**
     * 消息序列；prompt 作为额外 user 消息追加。
     */
    @Builder.Default
    private List<ChatMessage> messages = new ArrayList<>();

    /**
     * 采样温度 0~2。
     */
    private Double temperature;

    /**
     * nucleus sampling。
     */
    private Double topP;

    /**
     * top-k 采样。
     */
    private Integer topK;

    /**
     * 最大生成 token 数。
     */
    private Integer maxTokens;

    /**
     * 思考模式开关（占坑字段）。
     */
    private Boolean thinking;

    /**
     * 工具调用开关（预留字段）。
     */
    private Boolean enableTools;
}
