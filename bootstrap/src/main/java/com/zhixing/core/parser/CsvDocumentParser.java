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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.TableBlock;

import org.springframework.stereotype.Component;

/**
 * CSV 结构化解析器：首行作表头，其余行作数据行，整文件解析为单个 TableBlock。
 */
@Component
public class CsvDocumentParser implements DocumentParser {

    @Override
    public boolean supports(String fileType) {
        return "csv".equals(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        List<List<String>> records = readCsv(content);
        if (records.isEmpty()) {
            return ParsedDocument.builder().docName(fileName).fileType("csv")
                    .blocks(List.of()).assets(List.of()).build();
        }
        List<String> header = records.get(0);
        List<List<String>> rows = records.subList(1, records.size());
        List<Block> blocks = List.of(new TableBlock(null, header, rows));
        return ParsedDocument.builder().docName(fileName).fileType("csv")
                .blocks(blocks).assets(List.of()).build();
    }

    private List<List<String>> readCsv(byte[] content) {
        List<List<String>> records = new ArrayList<>();
        List<String> current = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean inQuotes = false;
        Reader reader = new InputStreamReader(new ByteArrayInputStream(content), StandardCharsets.UTF_8);
        int ch;
        try {
            while ((ch = reader.read()) != -1) {
                char c = (char) ch;
                if (inQuotes) {
                    if (c == '"') {
                        inQuotes = false;
                    } else {
                        cell.append(c);
                    }
                    continue;
                }
                switch (c) {
                    case '"' -> inQuotes = true;
                    case ',' -> {
                        current.add(cell.toString().trim());
                        cell.setLength(0);
                    }
                    case '\n' -> {
                        current.add(cell.toString().trim());
                        cell.setLength(0);
                        records.add(current);
                        current = new ArrayList<>();
                    }
                    default -> cell.append(c);
                }
            }
        } catch (IOException ex) {
            throw new IllegalStateException("CSV 读取失败", ex);
        }
        if (!cell.isEmpty() || !current.isEmpty()) {
            current.add(cell.toString().trim());
            records.add(current);
        }
        return records;
    }
}
