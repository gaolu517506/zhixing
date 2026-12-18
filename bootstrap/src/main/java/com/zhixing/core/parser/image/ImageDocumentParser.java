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

package com.zhixing.core.parser.image;

import java.util.List;

import com.zhixing.core.parser.DocumentParser;
import com.zhixing.core.parser.model.AssetRef;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.ParagraphBlock;

import org.springframework.stereotype.Component;

/**
 * 图片解析器：把图片交给 VLM 描述接口转写为自包含知识文本（OCR + 结构转写），
 * 产出一个段落块；VLM 能力经 {@link ImageVlmDescriber} 注入（infra-ai 合流前打桩）。
 */
@Component
public class ImageDocumentParser implements DocumentParser {

    private final ImageVlmDescriber vlmDescriber;
    private final ImageParseProperties properties;

    public ImageDocumentParser(ImageVlmDescriber vlmDescriber, ImageParseProperties properties) {
        this.vlmDescriber = vlmDescriber;
        this.properties = properties;
    }

    @Override
    public boolean supports(String fileType) {
        return "png".equals(fileType) || "jpg".equals(fileType)
                || "jpeg".equals(fileType) || "svg".equals(fileType);
    }

    @Override
    public ParsedDocument parse(String fileName, byte[] content) {
        String description = vlmDescriber.describe(content, properties.getDescriptionPrompt(),
                properties.getMaxOutputTokens());
        List<com.zhixing.core.parser.model.Block> blocks = List.of(new ParagraphBlock(null, description));
        AssetRef asset = AssetRef.builder().storagePath(fileName).build();
        return ParsedDocument.builder().docName(fileName).fileType("image")
                .blocks(blocks).assets(List.of(asset)).build();
    }
}
