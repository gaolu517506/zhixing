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

package com.zhixing.ingestion.engine;

import java.util.Map;

import com.zhixing.ingestion.domain.context.IngestionContext;

import org.springframework.stereotype.Component;

/**
 * 节点条件求值器：对节点 condition 配置（JSON Map）按 AND 语义求值，决定节点是否执行；
 * 支持谓词：textNotEmpty / minTextLength / maxTextLength / metadataKey / nodeOutput。
 * condition 为 null 或空 → 无条件执行（true）；未知谓词键忽略（宽松兼容）。
 */
@Component
public class ConditionEvaluator {

    /**
     * 求值条件。
     */
    public boolean evaluate(Map<String, Object> condition, IngestionContext context) {
        if (condition == null || condition.isEmpty()) {
            return true;
        }
        String text = context == null || context.getDocument() == null
                ? "" : context.getDocument().effectiveText();
        if (text == null) {
            text = "";
        }

        if (condition.containsKey("textNotEmpty")) {
            boolean expectNotEmpty = Boolean.parseBoolean(String.valueOf(condition.get("textNotEmpty")));
            boolean notEmpty = !text.isBlank();
            if (notEmpty != expectNotEmpty) {
                return false;
            }
        }
        if (condition.containsKey("minTextLength")) {
            int min = parseInt(condition.get("minTextLength"), 0);
            if (text.length() < min) {
                return false;
            }
        }
        if (condition.containsKey("maxTextLength")) {
            int max = parseInt(condition.get("maxTextLength"), Integer.MAX_VALUE);
            if (text.length() > max) {
                return false;
            }
        }
        if (condition.containsKey("metadataKey")) {
            String key = String.valueOf(condition.get("metadataKey"));
            Object value = context == null || context.getMetadata() == null
                    ? null : context.getMetadata().get(key);
            if (value == null || String.valueOf(value).isBlank()) {
                return false;
            }
        }
        if (condition.containsKey("nodeOutput")) {
            String nodeId = String.valueOf(condition.get("nodeOutput"));
            if (context == null || context.getNodeOutputs() == null
                    || !context.getNodeOutputs().containsKey(nodeId)) {
                return false;
            }
        }
        return true;
    }

    private int parseInt(Object value, int defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }
}
