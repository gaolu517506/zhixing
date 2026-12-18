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
 * 重排服务门面：检索链路唯一依赖的重排入口——候选路由与 noop 兜底收敛在实现之后
 * （rerank 服务不可用时检索管线不中断，信号质量降级由 noop 结果承载）。
 */
public interface RerankService {

    /**
     * 重排：结果按相关性降序，至多 topN 条；Result.index 对应 documents 原下标。
     */
    List<RerankClient.Result> rerank(String query, List<String> documents, int topN);
}
