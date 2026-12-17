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

package com.zhixing.infra.token;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 启发式 token 计数断言：CJK 1 token/字、非 CJK 4 字符 ≈ 1 token、混合文本分部累计。
 */
class HeuristicTokenCounterServiceTest {

    private final HeuristicTokenCounterService counter = new HeuristicTokenCounterService();

    @Test
    void nullAndBlankCountZero() {
        assertEquals(0, counter.countTokens(null));
        assertEquals(0, counter.countTokens(""));
        assertEquals(0, counter.countTokens("   "));
    }

    @Test
    void cjkCountsOnePerCharacter() {
        assertEquals(4, counter.countTokens("你好世界"));
        assertEquals(2, counter.countTokens("知行"));
    }

    @Test
    void asciiCountsFourCharsPerToken() {
        assertEquals(3, counter.countTokens("hello world"), "11 字符 → ceil(11/4)=3");
        assertEquals(2, counter.countTokens("hello"), "5 字符 → ceil(5/4)=2");
        assertEquals(1, counter.countTokens("ab"));
    }

    @Test
    void mixedTextAccumulatesBothParts() {
        assertEquals(4, counter.countTokens("你好 world"), "CJK 2 + ceil(6/4)=2");
        assertEquals(7, counter.countTokens("知行平台 zhixing v1"), "CJK 4 + 非CJK 11 字符 → ceil(11/4)=3");
    }

    @Test
    void japaneseKanaCountsAsCjk() {
        assertEquals(5, counter.countTokens("こんにちは"), "5 个假名按字计");
    }

    @Test
    void estimateNeverNegativeAndMonotonic() {
        String shortText = "短文本";
        String longText = shortText + "以及一段更长的描述内容用来验证单调性";
        assertTrue(counter.countTokens(shortText) > 0);
        assertTrue(counter.countTokens(longText) >= counter.countTokens(shortText), "单调不减");
    }
}
