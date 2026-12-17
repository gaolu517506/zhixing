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

package com.zhixing.infra.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * LLM 输出清洗断言：思考残留标签剥离、代码围栏剥离、null 安全永不抛。
 */
class LLMResponseCleanerTest {

    @Test
    void nullSafety() {
        assertNull(LLMResponseCleaner.clean(null));
    }

    @Test
    void plainTextPassesThrough() {
        assertEquals("普通回答", LLMResponseCleaner.clean("  普通回答  "));
    }

    @Test
    void pairedThinkTagsStrippedWithContent() {
        String raw = "<think>内部推理过程</think>最终回答";
        assertEquals("最终回答", LLMResponseCleaner.clean(raw));
    }

    @Test
    void orphanThinkTagsKeepContent() {
        assertEquals("只有回答", LLMResponseCleaner.clean("</think>只有回答"));
        assertEquals("只有回答", LLMResponseCleaner.clean("<think>只有回答"));
    }

    @Test
    void pairedCodeFenceStripped() {
        String raw = "```json\n{\"a\":1}\n```";
        assertEquals("{\"a\":1}", LLMResponseCleaner.clean(raw));
    }

    @Test
    void unpairedCodeFenceKeptAsIs() {
        String raw = "```json\n{\"a\":1}";
        assertEquals(raw, LLMResponseCleaner.clean(raw).trim());
    }
}
