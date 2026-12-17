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

/**
 * LLM 输出清洗（静态纯函数）：模型回答的后处理——剥离思考残留标签与代码围栏，
 * 供工具参数解析与回答落库前的统一规整。输入 null 恒返回 null、永不抛异常。
 */
public final class LLMResponseCleaner {

    /**
     * 思考残留标签（部分供应商在正文流混出 think 标签时的兜底剥离）。
     */
    private static final String THINK_OPEN = "<think>";

    private static final String THINK_CLOSE = "</think>";

    private LLMResponseCleaner() {
    }

    /**
     * 清洗模型输出：剥 {@code <think>...</think>} 残留、剥首尾成对代码围栏、trim。
     * null 恒返回 null，永不抛异常。
     */
    public static String clean(String raw) {
        if (raw == null) {
            return null;
        }
        String cleaned = stripThinkResidue(raw);
        cleaned = stripCodeFence(cleaned);
        return cleaned.trim();
    }

    /**
     * 剥思考残留：完整成对标签连同内容剥离；仅存的孤立开/闭标签剥标签留内容。
     */
    private static String stripThinkResidue(String text) {
        String result = text;
        int open = result.indexOf(THINK_OPEN);
        while (open >= 0) {
            int close = result.indexOf(THINK_CLOSE, open);
            if (close >= 0) {
                result = result.substring(0, open) + result.substring(close + THINK_CLOSE.length());
            } else {
                // 孤立开标签：剥标签留内容
                result = result.substring(0, open)
                        + result.substring(open + THINK_OPEN.length());
            }
            open = result.indexOf(THINK_OPEN);
        }
        return result.replace(THINK_CLOSE, "");
    }

    /**
     * 剥首尾成对代码围栏（``` 或 ```lang）：仅当围栏成对包裹全文时剥离。
     */
    private static String stripCodeFence(String text) {
        String trimmed = text.trim();
        if (!trimmed.startsWith("```")) {
            return text;
        }
        int firstNewline = trimmed.indexOf('\n');
        if (firstNewline < 0) {
            return text;
        }
        int lastFence = trimmed.lastIndexOf("```");
        if (lastFence <= firstNewline) {
            return text;
        }
        return trimmed.substring(firstNewline + 1, lastFence);
    }
}
