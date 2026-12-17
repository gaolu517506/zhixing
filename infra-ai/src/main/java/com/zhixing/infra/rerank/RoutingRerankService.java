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

import lombok.extern.slf4j.Slf4j;

/**
 * 重排路由服务：ai.rerank.candidates 按优先级降级调用——真实候选（bailian qwen3-rerank）
 * 失败逐个切换，兜底候选 rerank-noop（priority 100，{@link NoopRerankClient}）永不失败；
 * 即便装配缺漏 noop（候选全败），本服务自身再以原序前 topN 兜底——保证检索管线
 * 在重排能力不可用时仍以「无重排」形态可用（config.md §5.6 兜底语义）。
 */
@Slf4j
public class RoutingRerankService implements RerankService {

    private final List<RerankClient> candidates;

    public RoutingRerankService(List<RerankClient> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalArgumentException("重排候选不能为空");
        }
        this.candidates = List.copyOf(candidates);
    }

    @Override
    public List<RerankClient.Result> rerank(String query, List<String> documents, int topN) {
        for (RerankClient candidate : candidates) {
            try {
                return candidate.rerank(query, documents, topN);
            } catch (RuntimeException e) {
                log.warn("重排候选失败降级: {} → {}", candidate.provider(), e.getMessage());
            }
        }
        log.warn("全部重排候选失败（含 noop 缺位防御），返回原序前 {} 条兜底", topN);
        return originalOrderFallback(documents, topN);
    }

    /**
     * 原序兜底（与 {@link NoopRerankClient} 同语义：不截断召回、score 0）。
     */
    private static List<RerankClient.Result> originalOrderFallback(List<String> documents, int topN) {
        int limit = Math.min(Math.max(topN, 0), documents.size());
        List<RerankClient.Result> results = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            results.add(new RerankClient.Result(i, 0f));
        }
        return results;
    }
}
