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
 * 向量化服务门面：检索链路唯一依赖的向量化入口——候选路由、降级、维度断言收敛在实现之后。
 */
public interface EmbeddingService {

    /**
     * 向量化维度（配置读取，契约钉死 1536——向量库 collection 与 pgvector 列宽按此建）。
     */
    int dimension();

    /**
     * 单文本向量化。
     *
     * @throws com.zhixing.framework.exception.RemoteException 全部候选不可用
     */
    float[] embed(String text);

    /**
     * 批量向量化：结果顺序与入参一致（检索入库主路径）。
     *
     * @throws com.zhixing.framework.exception.RemoteException 全部候选不可用
     */
    List<float[]> embedBatch(List<String> texts);
}
