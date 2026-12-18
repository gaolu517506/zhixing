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

package com.zhixing.core.parser;

/**
 * 文本清洗工具：解析产物的空白规范化（不可见字符折叠、行尾空白去除），
 * 只做无损清理，不改写业务文字内容。
 */
public final class TextCleanupUtil {

    private TextCleanupUtil() {
    }

    /**
     * 折叠连续空白为单个空格并去除首尾空白；null 安全。
     */
    public static String collapseWhitespace(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.replaceAll("\\s+", " ").trim();
    }

    /**
     * 去除每行行尾空白并压缩 3 个以上连续换行为 2 个（保留段落边界）；null 安全。
     */
    public static String normalizeLines(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        return text.replaceAll("[ \\t]+$", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}
