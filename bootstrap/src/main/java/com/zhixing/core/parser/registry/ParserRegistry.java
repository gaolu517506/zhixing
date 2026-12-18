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

package com.zhixing.core.parser.registry;

import java.util.List;

import com.zhixing.core.parser.DocumentParser;
import com.zhixing.core.parser.ParserType;
import com.zhixing.core.parser.model.ParsedDocument;

import org.springframework.stereotype.Component;

/**
 * 解析器注册表：按文件类型在候选解析器中选中第一个 supports 命中的实现并分发；
 * 未命中抛 IllegalStateException 由摄取内核转 failed（不静默落空文档）。
 */
@Component
public class ParserRegistry {

    private final List<DocumentParser> parsers;

    public ParserRegistry(List<DocumentParser> parsers) {
        this.parsers = parsers;
    }

    /**
     * 按文件类型解析文档。
     *
     * @param fileType 小写扩展名
     */
    public ParsedDocument parse(String fileName, String fileType, byte[] content) {
        return parsers.stream()
                .filter(parser -> parser.supports(fileType))
                .findFirst()
                .map(parser -> parser.parse(fileName, content))
                .orElseThrow(() -> new IllegalStateException("暂不支持解析的文件类型: " + fileType));
    }

    /**
     * 指定解析器类型解析（MinerU 等 SaaS 档位显式指定时使用）。
     */
    public ParsedDocument parseWith(ParserType parserType, String fileName, byte[] content) {
        return parsers.stream()
                .filter(parser -> parserType(parser) == parserType)
                .findFirst()
                .map(parser -> parser.parse(fileName, content))
                .orElseThrow(() -> new IllegalStateException("解析器未注册: " + parserType));
    }

    private ParserType parserType(DocumentParser parser) {
        if (parser instanceof com.zhixing.core.parser.MarkdownDocumentParser) {
            return ParserType.MARKDOWN;
        }
        if (parser instanceof com.zhixing.core.parser.CsvDocumentParser) {
            return ParserType.CSV;
        }
        if (parser instanceof com.zhixing.core.parser.excel.ExcelDocumentParser) {
            return ParserType.EXCEL;
        }
        if (parser instanceof com.zhixing.core.parser.image.ImageDocumentParser) {
            return ParserType.IMAGE;
        }
        if (parser instanceof com.zhixing.core.parser.mineru.MinerUDocumentParser) {
            return ParserType.MINERU;
        }
        if (parser instanceof com.zhixing.core.parser.TikaDocumentParser) {
            return ParserType.TIKA;
        }
        return ParserType.TEXT;
    }
}
