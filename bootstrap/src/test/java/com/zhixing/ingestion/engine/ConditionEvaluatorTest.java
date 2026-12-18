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

import java.util.LinkedHashMap;
import java.util.Map;

import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.context.StructuredDocument;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 节点条件求值矩阵：五类谓词 + AND 组合 + 空条件。
 */
class ConditionEvaluatorTest {

    private final ConditionEvaluator evaluator = new ConditionEvaluator();

    private IngestionContext context(String text) {
        StructuredDocument document = new StructuredDocument();
        document.setRawText(text);
        return IngestionContext.builder().document(document).build();
    }

    @Test
    @DisplayName("null / 空条件无条件执行")
    void emptyConditionAlwaysTrue() {
        assertThat(evaluator.evaluate(null, context("x"))).isTrue();
        assertThat(evaluator.evaluate(Map.of(), context("x"))).isTrue();
    }

    @Test
    @DisplayName("textNotEmpty 正反两态")
    void textNotEmpty() {
        assertThat(evaluator.evaluate(Map.of("textNotEmpty", true), context("内容"))).isTrue();
        assertThat(evaluator.evaluate(Map.of("textNotEmpty", true), context("  "))).isFalse();
        assertThat(evaluator.evaluate(Map.of("textNotEmpty", false), context("  "))).isTrue();
        assertThat(evaluator.evaluate(Map.of("textNotEmpty", false), context("内容"))).isFalse();
    }

    @Test
    @DisplayName("minTextLength / maxTextLength 边界")
    void textLengthBounds() {
        assertThat(evaluator.evaluate(Map.of("minTextLength", 5), context("12345"))).isTrue();
        assertThat(evaluator.evaluate(Map.of("minTextLength", 5), context("1234"))).isFalse();
        assertThat(evaluator.evaluate(Map.of("maxTextLength", 5), context("12345"))).isTrue();
        assertThat(evaluator.evaluate(Map.of("maxTextLength", 5), context("123456"))).isFalse();
    }

    @Test
    @DisplayName("metadataKey 有值通过 / 缺失拒绝")
    void metadataKey() {
        IngestionContext ctx = context("x");
        ctx.getMetadata().put("category", "制度");
        assertThat(evaluator.evaluate(Map.of("metadataKey", "category"), ctx)).isTrue();
        assertThat(evaluator.evaluate(Map.of("metadataKey", "department"), ctx)).isFalse();
    }

    @Test
    @DisplayName("nodeOutput 依赖上游输出在场")
    void nodeOutputPresent() {
        IngestionContext ctx = context("x");
        assertThat(evaluator.evaluate(Map.of("nodeOutput", "parser-1"), ctx)).isFalse();
        ctx.getNodeOutputs().put("parser-1", Map.of("blockCount", 1));
        assertThat(evaluator.evaluate(Map.of("nodeOutput", "parser-1"), ctx)).isTrue();
    }

    @Test
    @DisplayName("多谓词 AND 组合（任一不满足即拒绝）")
    void conjunction() {
        Map<String, Object> condition = new LinkedHashMap<>();
        condition.put("textNotEmpty", true);
        condition.put("minTextLength", 3);
        assertThat(evaluator.evaluate(condition, context("abc"))).isTrue();
        assertThat(evaluator.evaluate(condition, context("ab"))).isFalse();
    }
}
