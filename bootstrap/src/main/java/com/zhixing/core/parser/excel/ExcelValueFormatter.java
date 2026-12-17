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

import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.springframework.stereotype.Component;

/**
 * Excel 单元格取值格式化：数值去尾零、日期按 yyyy-MM-dd HH:mm:ss、布尔转中文语义，
 * 公式单元格取缓存的计算结果。
 */
@Component
public class ExcelValueFormatter {

    private final DataFormatter dataFormatter = new DataFormatter();
    private final DecimalFormat numberFormat = new DecimalFormat("#.########");

    /**
     * 按单元格类型渲染字符串值；空单元格返回空串。
     */
    public String format(Cell cell) {
        if (cell == null) {
            return "";
        }
        switch (cell.getCellType()) {
            case STRING -> {
                return cell.getStringCellValue().trim();
            }
            case NUMERIC -> {
                if (org.apache.poi.ss.usermodel.DateUtil.isCellDateFormatted(cell)) {
                    Date date = cell.getDateCellValue();
                    return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date);
                }
                return numberFormat.format(cell.getNumericCellValue());
            }
            case BOOLEAN -> {
                return Boolean.TRUE.equals(cell.getBooleanCellValue()) ? "是" : "否";
            }
            case FORMULA -> {
                return dataFormatter.formatCellValue(cell).trim();
            }
            case BLANK, _NONE, ERROR -> {
                return "";
            }
            default -> {
                return "";
            }
        }
    }

    /**
     * 类型无关文本兜底（超链接等富对象场景）。
     */
    public String formatAsText(Cell cell) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return "";
        }
        return dataFormatter.formatCellValue(cell).trim();
    }
}
