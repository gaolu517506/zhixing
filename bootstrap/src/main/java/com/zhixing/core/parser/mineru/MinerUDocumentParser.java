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

package com.zhixing.core.parser.mineru;

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.zhixing.core.parser.DocumentParser;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.ParagraphBlock;
import com.zhixing.core.parser.registry.ParseProfile;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/**
 * MinerU 解析器：pdf/word/ppt 高精度 SaaS 解析（提交 → 上传 → 轮询 → 解包 → 块化）；
 * SaaS 结果为 markdown 全文，复用 MarkdownDocumentParser 结构化。
 */
@Component
public class MinerUDocumentParser implements DocumentParser {

    private final MinerUPollingExecutor pollingExecutor;
    private final com.zhixing.core.parser.MarkdownDocumentParser markdownParser;

    public MinerUDocumentParser(MinerUPollingExecutor pollingExecutor,
                                com.zhixing.core.parser.MarkdownDocumentParser markdownParser) {
        this.pollingExecutor = pollingExecutor;
        this.markdownParser = markdownParser;
    }

    @Override
    public boolean supports(String fileType) {
        return false;
    }

    /**
     * 支持 ADVANCED 档位的 pdf/word/ppt（由 ParserRegistry 按 ParseProfile 分发）。
     */
    public boolean supportsProfile(ParseProfile profile, String fileType) {
        return profile == ParseProfile.ADVANCED
                && List.of("pdf", "doc", "docx", "ppt", "pptx").contains(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        MinerUResultUnpacker.Unpacked unpacked = pollingExecutor.submitAndWait(fileName, content);
        ParsedDocument structured = markdownParser.parse(fileName,
                unpacked.markdown().getBytes(StandardCharsets.UTF_8));
        return ParsedDocument.builder().docName(fileName).fileType("mineru")
                .blocks(structured.getBlocks()).assets(structured.getAssets()).build();
    }

    /**
     * MinerU 配置绑定注册。
     */
    @Configuration
    static class MinerUPropertiesBinding {

        @Bean
        MinerUProperties mineruProperties() {
            return new MinerUProperties();
        }
    }
}
