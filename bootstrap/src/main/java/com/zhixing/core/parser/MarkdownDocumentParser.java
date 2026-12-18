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

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.parser.model.AssetRef;
import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.CodeBlock;
import com.zhixing.core.parser.model.HeadingBlock;
import com.zhixing.core.parser.model.HtmlTableBlock;
import com.zhixing.core.parser.model.ImageBlock;
import com.zhixing.core.parser.model.ListBlock;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.ParagraphBlock;
import com.zhixing.core.parser.model.TableBlock;

import org.springframework.stereotype.Component;

/**
 * Markdown 结构化解析器：标题/段落/列表/表格/HTML 表格/代码块/图片 → 语义块序列；
 * 连续非空行合并为单段，块序保持原文顺序。
 */
@Component
public class MarkdownDocumentParser implements DocumentParser {

    @Override
    public boolean supports(String fileType) {
        return "md".equals(fileType) || "markdown".equals(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        String[] lines = text.replace("\r\n", "\n").split("\n", -1);
        List<Block> blocks = new ArrayList<>();
        List<AssetRef> assets = new ArrayList<>();

        List<String> paragraphBuffer = new ArrayList<>();
        List<String> listBuffer = new ArrayList<>();
        Boolean listOrdered = null;
        boolean inCodeFence = false;
        StringBuilder codeBuffer = new StringBuilder();
        String codeLanguage = "";
        List<String> tableBuffer = new ArrayList<>();

        for (String rawLine : lines) {
            String line = rawLine.stripTrailing();
            if (line.trim().startsWith("```")) {
                if (!inCodeFence) {
                    flushParagraph(paragraphBuffer, blocks);
                    flushList(listBuffer, listOrdered, blocks);
                    flushTable(tableBuffer, blocks);
                    inCodeFence = true;
                    codeBuffer.setLength(0);
                    codeLanguage = line.trim().substring(3).trim();
                } else {
                    blocks.add(new CodeBlock(null, codeLanguage, codeBuffer.toString()));
                    inCodeFence = false;
                }
                continue;
            }
            if (inCodeFence) {
                codeBuffer.append(line).append('\n');
                continue;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                flushParagraph(paragraphBuffer, blocks);
                flushList(listBuffer, listOrdered, blocks);
                flushTable(tableBuffer, blocks);
                continue;
            }
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                flushParagraph(paragraphBuffer, blocks);
                flushList(listBuffer, listOrdered, blocks);
                tableBuffer.add(trimmed);
                continue;
            }
            if (trimmed.toLowerCase().startsWith("<table")) {
                flushParagraph(paragraphBuffer, blocks);
                flushList(listBuffer, listOrdered, blocks);
                flushTable(tableBuffer, blocks);
                blocks.add(new HtmlTableBlock(null, collectHtmlTable(trimmed, lines)));
                continue;
            }
            if (trimmed.matches("^#{1,6} .*")) {
                flushParagraph(paragraphBuffer, blocks);
                flushList(listBuffer, listOrdered, blocks);
                flushTable(tableBuffer, blocks);
                int level = trimmed.indexOf(' ') - trimmed.indexOf('#');
                blocks.add(new HeadingBlock(null, level, trimmed.substring(trimmed.indexOf(' ') + 1).trim()));
                continue;
            }
            if (trimmed.matches("^[-*+] .+") || trimmed.matches("^\\d+\\. .+")) {
                flushParagraph(paragraphBuffer, blocks);
                flushTable(tableBuffer, blocks);
                boolean ordered = trimmed.matches("^\\d+\\. .+");
                if (listOrdered != null && listOrdered != ordered) {
                    flushList(listBuffer, listOrdered, blocks);
                }
                listOrdered = ordered;
                listBuffer.add(trimmed.substring(trimmed.indexOf(' ') + 1).trim());
                continue;
            }
            java.util.regex.Matcher image = java.util.regex.Pattern
                    .compile("^!\\[([^\\]]*)\\]\\(([^)]+)\\)$").matcher(trimmed);
            if (image.matches()) {
                flushParagraph(paragraphBuffer, blocks);
                flushList(listBuffer, listOrdered, blocks);
                flushTable(tableBuffer, blocks);
                AssetRef asset = AssetRef.builder().sourceUrl(image.group(2)).build();
                assets.add(asset);
                blocks.add(new ImageBlock(null, image.group(1), asset));
                continue;
            }
            flushList(listBuffer, listOrdered, blocks);
            flushTable(tableBuffer, blocks);
            paragraphBuffer.add(trimmed);
        }
        flushParagraph(paragraphBuffer, blocks);
        flushList(listBuffer, listOrdered, blocks);
        flushTable(tableBuffer, blocks);

        return ParsedDocument.builder()
                .docName(fileName)
                .fileType("md")
                .blocks(blocks)
                .assets(assets)
                .build();
    }

    private void flushParagraph(List<String> buffer, List<Block> blocks) {
        if (!buffer.isEmpty()) {
            blocks.add(new ParagraphBlock(null, String.join("\n", buffer)));
            buffer.clear();
        }
    }

    private void flushList(List<String> buffer, Boolean ordered, List<Block> blocks) {
        if (!buffer.isEmpty()) {
            blocks.add(new ListBlock(null, new ArrayList<>(buffer), ordered));
            buffer.clear();
        }
    }

    private void flushTable(List<String> buffer, List<Block> blocks) {
        if (buffer.isEmpty()) {
            return;
        }
        List<String> header = splitRow(buffer.get(0));
        List<List<String>> rows = new ArrayList<>();
        for (int i = 1; i < buffer.size(); i++) {
            String row = buffer.get(i);
            if (row.matches("^\\|[\\s:|-]+\\|$")) {
                continue;
            }
            rows.add(splitRow(row));
        }
        blocks.add(new TableBlock(null, header, rows));
        buffer.clear();
    }

    private List<String> splitRow(String row) {
        String body = row.substring(1, row.endsWith("|") ? row.length() - 1 : row.length());
        List<String> cells = new ArrayList<>();
        for (String cell : body.split("\\|", -1)) {
            cells.add(cell.trim());
        }
        return cells;
    }

    private String collectHtmlTable(String firstLine, String[] lines) {
        StringBuilder sb = new StringBuilder(firstLine).append('\n');
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.equalsIgnoreCase("</table>")) {
                sb.append(trimmed);
                break;
            }
            if (trimmed.equalsIgnoreCase(firstLine.trim())) {
                continue;
            }
            sb.append(trimmed).append('\n');
        }
        return sb.toString();
    }
}
