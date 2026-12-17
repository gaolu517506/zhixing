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
 * 会话记忆配置校验器：校验 rag.memory 段的基础取值约束（config.md §6.6）。
 *
 * <p>校验语义：history-keep-turns ≥ 0；summary-enabled=true 时 summary-start-turns
 * 必须大于 history-keep-turns（超出原文保留轮数后才进入摘要压缩）；summary-max-chars
 * 与 title-max-length 必须为正数。
 * 本类为启动期最小可用实现，细节校验由后续窗口增强。
 */
public class MemoryConfigValidator {

    public void validate(ConfigurableEnvironment environment) {
        List<String> violations = new ArrayList<>();

        Integer historyKeepTurns = readPositive(environment, "history-keep-turns", true, violations);
        Boolean summaryEnabled = readBoolean(environment, "summary-enabled");
        Integer summaryStartTurns = readPositive(environment, "summary-start-turns", false, violations);
        readPositive(environment, "summary-max-chars", false, violations);
        readPositive(environment, "title-max-length", false, violations);

        if (Boolean.TRUE.equals(summaryEnabled)
                && historyKeepTurns != null && summaryStartTurns != null
                && summaryStartTurns <= historyKeepTurns) {
            violations.add("rag.memory.summary-start-turns（" + summaryStartTurns + "）须大于 history-keep-turns（" + historyKeepTurns + "）");
        }

        if (!violations.isEmpty()) {
            throw new RetrievalConfigException("会话记忆配置校验失败：" + String.join("；", violations));
        }
    }

    private Integer readPositive(ConfigurableEnvironment environment, String key, boolean allowZero, List<String> violations) {
        String raw = environment.getProperty("rag.memory." + key);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        int value;
        try {
            value = Integer.parseInt(raw.trim());
        } catch (NumberFormatException ex) {
            violations.add("rag.memory." + key + " 必须为整数，当前值 = " + raw);
            return null;
        }
        if (value < 0 || (!allowZero && value <= 0)) {
            violations.add("rag.memory." + key + " 取值不合法，当前值 = " + value);
            return null;
        }
        return value;
    }

    private Boolean readBoolean(ConfigurableEnvironment environment, String key) {
        String raw = environment.getProperty("rag.memory." + key);
        return raw == null ? null : Boolean.parseBoolean(raw.trim());
    }
}
