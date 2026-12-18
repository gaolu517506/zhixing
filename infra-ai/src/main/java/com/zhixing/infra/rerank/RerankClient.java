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

package com.zhixing.infra.rerank;

import java.util.List;

/**
 * 重排客户端（扩展点）：对检索候选文档按 query 相关性精排——检索漏斗最后一道质量闸。
 * 一个实例绑定一个供应商端点 × 一个重排模型（候选粒度，ai.rerank.candidates[]）。
 */
public interface RerankClient {

    /**
     * 供应商标识（ai.providers 配置键；noop 为内置兜底）。
     */
    String provider();

    /**
     * 重排：返回按相关性降序的结果列表（含原文档下标与相关性分数），至多 topN 条。
     *
     * @param query 查询文本
     * @param documents 候选文档列表（与 Result.index 对应）
     * @param topN 返回条数上限
     * @throws com.zhixing.framework.exception.RemoteException 调用失败（路由层降级承担）
     */
    List<Result> rerank(String query, List<String> documents, int topN);

    /**
     * 单条重排结果：index 为原文档下标（供上层取回原文），score 为相关性分数（供应商语义，降序排列）。
     */
    record Result(int index, float score) {
    }
}
