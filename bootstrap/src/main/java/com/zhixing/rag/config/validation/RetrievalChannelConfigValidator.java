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

package com.zhixing.rag.config.validation;

import java.util.ArrayList;
import java.util.List;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * 检索通道配置校验器：校验 rag.search 漏斗三段预算单调收窄与通道开关的前置条件。
 *
 * <p>校验语义（config.md §6.10）：
 * <ul>
 *   <li>recall-budget ≥ default-top-k（0 = 回退 default-top-k，不校验）；</li>
 *   <li>rerank-candidate-limit ≥ default-top-k（≤ 0 = 不截断，不校验）；</li>
 *   <li>keyword 通道开启的前置条件：rag.keyword.type = es；</li>
 *   <li>graph 通道开启的前置条件：rag.graph.type = lightrag。</li>
 * </ul>
 * 本类为启动期最小可用实现，细节校验由后续窗口增强。
 */
public class RetrievalChannelConfigValidator {

    private static final String PROPERTY_PREFIX = "rag.search.";

    public void validate(ConfigurableEnvironment environment) {
        List<String> violations = new ArrayList<>();

        Integer defaultTopK = getInteger(environment, "default-top-k");
        Integer recallBudget = getInteger(environment, "recall-budget");
        Integer rerankCandidateLimit = getInteger(environment, "fusion.rerank-candidate-limit");

        if (defaultTopK != null && defaultTopK <= 0) {
            violations.add("rag.search.default-top-k 必须为正数，当前值 = " + defaultTopK);
        }
        if (defaultTopK != null && recallBudget != null && recallBudget > 0 && recallBudget < defaultTopK) {
            violations.add("rag.search.recall-budget（" + recallBudget + "）须 ≥ default-top-k（" + defaultTopK + "），0 表示回退 default-top-k");
        }
        if (defaultTopK != null && rerankCandidateLimit != null && rerankCandidateLimit > 0 && rerankCandidateLimit < defaultTopK) {
            violations.add("rag.search.fusion.rerank-candidate-limit（" + rerankCandidateLimit + "）须 ≥ default-top-k（" + defaultTopK + "），≤ 0 表示不截断");
        }

        if (isChannelEnabled(environment, "channels.keyword.enabled")
                && !"es".equals(environment.getProperty("rag.keyword.type"))) {
            violations.add("rag.search.channels.keyword.enabled=true 需要 rag.keyword.type=es，当前值 = " + environment.getProperty("rag.keyword.type"));
        }
        if (isChannelEnabled(environment, "channels.graph.enabled")
                && !"lightrag".equals(environment.getProperty("rag.graph.type"))) {
            violations.add("rag.search.channels.graph.enabled=true 需要 rag.graph.type=lightrag，当前值 = " + environment.getProperty("rag.graph.type"));
        }

        if (!violations.isEmpty()) {
            throw new RetrievalConfigException("检索通道配置校验失败：" + String.join("；", violations));
        }
    }

    private Integer getInteger(ConfigurableEnvironment environment, String key) {
        String raw = environment.getProperty(PROPERTY_PREFIX + key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.valueOf(raw.trim());
        } catch (NumberFormatException ex) {
            throw new RetrievalConfigException("rag.search." + key + " 必须为整数，当前值 = " + raw);
        }
    }

    private boolean isChannelEnabled(ConfigurableEnvironment environment, String key) {
        return Boolean.parseBoolean(environment.getProperty(PROPERTY_PREFIX + key));
    }
}
