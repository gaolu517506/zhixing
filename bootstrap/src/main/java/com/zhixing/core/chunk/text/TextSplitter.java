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

package com.zhixing.core.chunk.text;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * 文本切分器：按字符预算切分长文本，支持相邻块重叠（重叠落在句读/空白边界优先），
 * 单段超预算且无边界可落时硬切。
 */
@Component
public class TextSplitter {

    /**
     * 切分文本为不超过 maxChars 的块序列，相邻块携带 overlap 字符重叠。
     */
    public List<String> split(String text, int maxChars, int overlap) {
        List<String> pieces = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return pieces;
        }
        int safeMax = Math.max(1, maxChars);
        int safeOverlap = Math.min(Math.max(0, overlap), safeMax / 2);
        String remainder = text.strip();
        while (!remainder.isEmpty()) {
            if (remainder.length() <= safeMax) {
                pieces.add(remainder);
                break;
            }
            int cut = boundary(remainder, safeMax);
            pieces.add(remainder.substring(0, cut).strip());
            int next = Math.max(cut - safeOverlap, cut > 0 ? cut - safeOverlap : 0);
            remainder = remainder.substring(next).strip();
        }
        return pieces;
    }

    /**
     * 在 [cut 候选上限] 内找最近的句子/空白边界，找不到则硬切。
     */
    private int boundary(String text, int maxChars) {
        int hardLimit = Math.min(maxChars, text.length());
        int window = hardLimit;
        int best = -1;
        for (int i = window; i > hardLimit / 2; i--) {
            char c = text.charAt(i - 1);
            if (c == '。' || c == '！' || c == '？' || c == '.' || c == '!' || c == '?' || c == '\n' || c == ';') {
                best = i;
                break;
            }
        }
        return best > 0 ? best : hardLimit;
    }
}
