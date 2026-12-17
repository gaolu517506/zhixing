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

import java.util.ArrayList;
import java.util.List;

/**
 * 重排兜底空实现（config.md §5.6 候选 rerank-noop，provider: noop，priority 100）：
 * 恒返回原序前 topN、score 0——保持检索管线可用（不截断召回），重排信号质量降级为
 * 「无重排」。真实候选全部失败时由 {@link RoutingRerankService} 兜底路由到本实现。
 */
public class NoopRerankClient implements RerankClient {

    /**
     * 兜底供应商标识（ai.rerank.candidates rerank-noop 的 provider 键）。
     */
    public static final String PROVIDER = "noop";

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public List<Result> rerank(String query, List<String> documents, int topN) {
        int limit = Math.min(Math.max(topN, 0), documents.size());
        List<Result> results = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            results.add(new Result(i, 0f));
        }
        return results;
    }
}
