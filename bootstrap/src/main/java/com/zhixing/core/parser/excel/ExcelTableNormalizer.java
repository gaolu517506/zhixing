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

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Component;

/**
 * Excel 表格规范化：把稀疏的 POI Sheet 收敛为等列数行列矩阵（空单元格补空串），
 * 首个非空行识别为表头。
 */
@Component
public class ExcelTableNormalizer {

    private final ExcelValueFormatter valueFormatter;

    public ExcelTableNormalizer(ExcelValueFormatter valueFormatter) {
        this.valueFormatter = valueFormatter;
    }

    /**
     * 规范化 Sheet 为 [表头, 数据行...]；空 Sheet 返回空结构。
     */
    public NormalizedTable normalize(Sheet sheet) {
        int firstRow = Math.max(0, sheet.getFirstRowNum());
        int lastRow = sheet.getLastRowNum();
        int columnCount = 0;
        List<List<String>> raw = new ArrayList<>();
        for (int i = firstRow; i <= lastRow; i++) {
            Row row = sheet.getRow(i);
            if (row == null) {
                continue;
            }
            columnCount = Math.max(columnCount, row.getLastCellNum());
            List<String> cells = new ArrayList<>();
            for (int c = 0; c < row.getLastCellNum(); c++) {
                Cell cell = row.getCell(c);
                cells.add(valueFormatter.format(cell));
            }
            raw.add(cells);
        }
        int width = columnCount;
        List<List<String>> padded = raw.stream().map(row -> {
            List<String> full = new ArrayList<>(row);
            while (full.size() < width) {
                full.add("");
            }
            return full;
        }).toList();
        if (padded.isEmpty()) {
            return new NormalizedTable(List.of(), List.of());
        }
        return new NormalizedTable(padded.get(0), padded.subList(1, padded.size()));
    }

    /**
     * 规范化结果：表头 + 等宽数据行。
     */
    public record NormalizedTable(List<String> header, List<List<String>> rows) {
    }
}
