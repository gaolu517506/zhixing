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

package com.zhixing.infra.embedding;

import java.util.List;

/**
 * 向量化客户端（扩展点）：一个实例绑定一个供应商端点 × 一个嵌入模型（候选粒度，
 * ai.embedding.candidates[]），批量向量化为检索地基。
 *
 * <p>失败语义：以异常透传失败（{@code RemoteException}），降级决策归
 * {@link RoutingEmbeddingService}——客户端不自行重试或兜底。</p>
 */
public interface EmbeddingClient {

    /**
     * 供应商标识（ai.providers 配置键；aihubmix/ollama 为扩展示例无配置段不可路由）。
     */
    String provider();

    /**
     * 本实例绑定的嵌入模型名（candidates[].model）。
     */
    String model();

    /**
     * 候选声明的向量维度（candidates[].dimension，契约钉死 1536）。
     */
    int dimension();

    /**
     * 批量向量化：结果顺序与入参文本顺序一一对应。
     *
     * @param texts 文本列表，非空
     * @return 向量列表（每项维度恒为 {@link #dimension()}）
     * @throws com.zhixing.framework.exception.RemoteException 调用失败（HTTP 非 2xx / IO / 响应不符）
     */
    List<float[]> embed(List<String> texts);
}
