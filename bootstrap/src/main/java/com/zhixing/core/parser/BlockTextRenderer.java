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

import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.CodeBlock;
import com.zhixing.core.parser.model.HeadingBlock;
import com.zhixing.core.parser.model.HtmlTableBlock;
import com.zhixing.core.parser.model.ImageBlock;
import com.zhixing.core.parser.model.ListBlock;
import com.zhixing.core.parser.model.ParagraphBlock;
import com.zhixing.core.parser.model.TableBlock;

/**
 * 块文本渲染器：把结构化块渲染回面向嵌入的纯文本（列表项合并、表格行转行文本、
 * 代码/HTML 表格原样保留），渲染结果与分块内容共用同一套语义。
 */
public final class BlockTextRenderer {

    private BlockTextRenderer() {
    }

    /**
     * 按块类型渲染纯文本；未知类型返回空串。
     */
    public static String render(Block block) {
        if (block instanceof ParagraphBlock paragraph) {
            return paragraph.getText() == null ? "" : paragraph.getText();
        }
        if (block instanceof HeadingBlock heading) {
            return heading.getText() == null ? "" : heading.getText();
        }
        if (block instanceof ListBlock list) {
            if (list.getItems() == null) {
                return "";
            }
            return String.join("\n", list.getItems());
        }
        if (block instanceof TableBlock table) {
            StringBuilder sb = new StringBuilder();
            if (table.getHeader() != null) {
                sb.append(String.join(" | ", table.getHeader())).append('\n');
            }
            if (table.getRows() != null) {
                table.getRows().forEach(row -> sb.append(String.join(" | ", row)).append('\n'));
            }
            return sb.toString().trim();
        }
        if (block instanceof HtmlTableBlock htmlTable) {
            return htmlTable.getRawHtml() == null ? "" : htmlTable.getRawHtml();
        }
        if (block instanceof CodeBlock code) {
            return code.getContent() == null ? "" : code.getContent();
        }
        if (block instanceof ImageBlock image) {
            return image.getAlt() == null ? "" : image.getAlt();
        }
        return "";
    }
}
