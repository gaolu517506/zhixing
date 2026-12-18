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

package com.zhixing.infra.enums;

/**
 * 模型能力标记：候选模型按能力归位到对应路由域（ai.* 各段配置的语义分类）。
 */
public enum ModelCapability {

    /**
     * 对话生成（ai.chat 候选）。
     */
    CHAT,

    /**
     * 向量化（ai.embedding 候选）。
     */
    EMBEDDING,

    /**
     * 重排（ai.rerank 候选）。
     */
    RERANK,

    /**
     * 图生文/多模态视觉（ai.vlm 候选）。
     */
    VISION,

    /**
     * 深度思考（ai.chat.candidates[].supports-thinking 标记的能力面）。
     */
    THINKING
}
