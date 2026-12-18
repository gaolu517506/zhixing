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

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.parser.DocumentParser;
import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.TableBlock;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

/**
 * Excel 解析器：每个 Sheet 产出一个 TableBlock（表头带 sheet 名标注），
 * 数据行中的超链接单元格经 ExcelHyperlinkResolver 补全为可读 URL 文本。
 */
@Component
public class ExcelDocumentParser implements DocumentParser {

    private final ExcelTableNormalizer normalizer;
    private final ExcelHyperlinkResolver hyperlinkResolver;

    public ExcelDocumentParser(ExcelTableNormalizer normalizer, ExcelHyperlinkResolver hyperlinkResolver) {
        this.normalizer = normalizer;
        this.hyperlinkResolver = hyperlinkResolver;
    }

    @Override
    public boolean supports(String fileType) {
        return "xls".equals(fileType) || "xlsx".equals(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        List<Block> blocks = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(content))) {
            for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
                Sheet sheet = workbook.getSheetAt(i);
                ExcelTableNormalizer.NormalizedTable table = normalizer.normalize(sheet);
                if (table.header().isEmpty()) {
                    continue;
                }
                List<List<String>> rows = hyperlinkResolver.resolve(sheet, table.rows());
                List<String> header = new ArrayList<>(table.header());
                header.set(0, header.get(0) + " (Sheet: " + sheet.getSheetName() + ")");
                blocks.add(new TableBlock(null, header, rows));
            }
        } catch (Exception ex) {
            throw new IllegalStateException("Excel 解析失败: " + ex.getMessage(), ex);
        }
        return ParsedDocument.builder().docName(fileName).fileType("excel")
                .blocks(blocks).assets(List.of()).build();
    }
}
