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

package com.zhixing.core.parser.excel;

import java.util.ArrayList;
import java.util.List;

import org.apache.poi.common.usermodel.Hyperlink;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Component;

/**
 * Excel 超链接补全：数据行中带超链接的单元格在原文后追加 (URL)，
 * 使链接地址进入分块文本可被检索。
 */
@Component
public class ExcelHyperlinkResolver {

    /**
     * 按 (rowIndex, columnIndex) 对齐补全超链接 URL；无链接单元格原样返回。
     */
    public List<List<String>> resolve(Sheet sheet, List<List<String>> rows) {
        List<List<String>> resolved = new ArrayList<>();
        for (int r = 0; r < rows.size(); r++) {
            List<String> sourceRow = rows.get(r);
            List<String> row = new ArrayList<>(sourceRow);
            Row poiRow = sheet.getRow(r + 1);
            if (poiRow != null) {
                for (int c = 0; c < row.size(); c++) {
                    Cell cell = poiRow.getCell(c);
                    Hyperlink link = cell == null ? null : cell.getHyperlink();
                    if (link != null && link.getAddress() != null) {
                        String url = link.getAddress().toString();
                        if (!row.get(c).contains(url)) {
                            row.set(c, row.get(c) + " (" + url + ")");
                        }
                    }
                }
            }
            resolved.add(row);
        }
        return resolved;
    }
}
