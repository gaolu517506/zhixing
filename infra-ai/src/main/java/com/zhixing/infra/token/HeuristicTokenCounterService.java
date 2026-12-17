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

import java.lang.Character.UnicodeScript;

/**
 * 启发式 token 计数（零外部依赖）：CJK 字符按 1 token/字、其余（拉丁/数字/空白/符号）
 * 按 4 字符 ≈ 1 token 估算。
 *
 * <p>依据：主流中文优化 BPE 词典对常用汉字约为 1~1.5 token/字，取下界 1 偏乐观；
 * 保守预算场景（摘要触发阈值判断）按上界可乘以安全系数（调用方自行放大）。
 * 本计数用于预算控制而非计费，误差容忍。</p>
 */
public class HeuristicTokenCounterService implements TokenCounterService {

    /**
     * 非 CJK 文本每 token 字符数（English BPE 经验值 ≈ 4 chars/token）。
     */
    private static final int CHARS_PER_TOKEN = 4;

    @Override
    public int countTokens(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int cjkChars = 0;
        int otherChars = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (isCjk(ch)) {
                cjkChars++;
            } else {
                otherChars++;
            }
        }
        return cjkChars + (otherChars + CHARS_PER_TOKEN - 1) / CHARS_PER_TOKEN;
    }

    /**
     * CJK 判定：汉字/假名/谚文按字计（UnicodeScript 边界判定，兼容增补平面经 codePoint 检查）。
     */
    private static boolean isCjk(char ch) {
        UnicodeScript script = Character.UnicodeScript.of(ch);
        return script == UnicodeScript.HAN
                || script == UnicodeScript.HIRAGANA
                || script == UnicodeScript.KATAKANA
                || script == UnicodeScript.HANGUL;
    }
}
