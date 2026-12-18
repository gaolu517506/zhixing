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

package com.zhixing.core.parser.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * HTML 表格块：含 rowspan/colspan/&lt;br&gt; 等复杂结构的表格，原样保留 HTML，
 * 分块时不拆分不转写（回答端以完整 HTML 块呈现）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class HtmlTableBlock extends Block {

    /** 原样 HTML（&lt;table&gt;...&lt;/table&gt;） */
    private String rawHtml;

    public HtmlTableBlock(Provenance provenance, String rawHtml) {
        super(BlockType.HTML_TABLE, provenance);
        this.rawHtml = rawHtml;
    }
}
