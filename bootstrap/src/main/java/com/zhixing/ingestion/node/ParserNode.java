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

package com.zhixing.ingestion.node;

import java.util.LinkedHashMap;
import java.util.Map;

import com.zhixing.core.parser.BlockTextRenderer;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.registry.ParserRegistry;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * Parser 节点：按文件类型经 ParserRegistry 解析为结构化块序列，
 * 渲染文本写入 document.rawText 供下游 enhancer/chunker 消费。
 */
@Component
@RequiredArgsConstructor
public class ParserNode extends IngestionNode {

    private final ParserRegistry parserRegistry;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.PARSER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        byte[] bytes = context.getDocument().getRawBytes();
        if (bytes == null) {
            throw new IllegalStateException("Parser 节点缺少输入字节（请先经 Fetcher 节点抓取）");
        }
        String fileName = context.getDocument().getFileName();
        String fileType = context.getDocument().getFileType();
        ParsedDocument parsed = parserRegistry.parse(fileName, fileType == null ? "txt" : fileType, bytes);
        context.getDocument().setBlocks(parsed.getBlocks());
        String rawText = parsed.getBlocks().stream()
                .map(BlockTextRenderer::render)
                .filter(text -> text != null && !text.isBlank())
                .reduce("", (a, b) -> a + (a.isEmpty() ? "" : "\n\n") + b)
                .strip();
        context.getDocument().setRawText(rawText);
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("blockCount", parsed.getBlocks() == null ? 0 : parsed.getBlocks().size());
        output.put("charCount", rawText.length());
        output.put("fileType", fileType);
        return output;
    }
}
