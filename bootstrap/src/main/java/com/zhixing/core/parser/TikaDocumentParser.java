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
import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.ParagraphBlock;

import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;

/**
 * Tika 通用解析器：pdf/doc/docx/ppt/txt 等二进制与纯文本格式的快速文本抽取；
 * 抽取文本按空行切段输出为段落块序列。
 */
@Component
public class TikaDocumentParser implements DocumentParser {

    private static final List<String> SUPPORTED = List.of(
            "pdf", "doc", "docx", "ppt", "pptx", "txt", "text", "html", "htm");

    @Override
    public boolean supports(String fileType) {
        return SUPPORTED.contains(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        String text = extractText(content);
        List<Block> blocks = new ArrayList<>();
        for (String section : text.replace("\r\n", "\n").split("\\n\\s*\\n")) {
            String cleaned = TextCleanupUtil.normalizeLines(section);
            if (!cleaned.isBlank()) {
                blocks.add(new ParagraphBlock(null, cleaned));
            }
        }
        return ParsedDocument.builder().docName(fileName).fileType("tika")
                .blocks(blocks).assets(List.of()).build();
    }

    private String extractText(byte[] content) {
        try (ByteArrayInputStream input = new ByteArrayInputStream(content)) {
            BodyContentHandler handler = new BodyContentHandler(-1);
            Metadata metadata = new Metadata();
            AutoDetectParser parser = new AutoDetectParser();
            parser.parse(input, handler, metadata);
            return handler.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Tika 解析失败: " + ex.getMessage(), ex);
        }
    }
}
