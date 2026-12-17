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

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 结构化表格块：表头与数据行（Markdown/Csv/Excel 等源）；
 * 含合并单元格等复杂结构的源走 {@link HtmlTableBlock} 原样保留。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class TableBlock extends Block {

    /** 表头（可为空表） */
    private List<String> header;

    /** 数据行 */
    private List<List<String>> rows;

    public TableBlock(Provenance provenance, List<String> header, List<List<String>> rows) {
        super(BlockType.TABLE, provenance);
        this.header = header;
        this.rows = rows;
    }
}
