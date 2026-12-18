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

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import com.zhixing.infra.vlm.VlmService;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 图片解析装配：ImageParseProperties 绑定 + ImageVlmDescriber 真实 VLM 适配器
 * （图片字节转 data URL + descriptionPrompt 调 VlmService.describe；冻结接口无 max-tokens 参数，
 * max-output-tokens 仅保留为属性配置）。
 */
@Configuration
public class ImageParserConfiguration {

    @Bean
    public ImageParseProperties imageParseProperties() {
        ImageParseProperties properties = new ImageParseProperties();
        properties.setDescriptionPrompt("""
                请把这张图片的内容转写成一段自包含的知识文本，用于知识库检索与问答，不要描述颜色、布局、字体等视觉样式。要求：
                1. 开头用一两句话说明这张图是什么（主题、类型、用途），让人不看图也能明白讲的是什么。
                2. 随后按图中的分组、层级、流程关系，完整转写所有文字内容（OCR），保留每个分组标题与其下属条目的归属关系，不要遗漏任何文字。
                3. 若是图表、架构图或流程图，请补充说明各部分之间的关系（如包含、调用、先后顺序），而不只是罗列文字。
                4. 保持术语准确完整，表述贴近用户可能的提问方式。
                5. 最后另起一行，用一句话自然引出图片（例如"下方为该内容对应的原始图片："），以便在这段文字后紧接着展示图片。""");
        return properties;
    }

    /**
     * 真实 VLM 适配器：图片字节转 data URL（PNG/JPEG/SVG/GIF 魔数嗅探）+ 提示词调 VlmService。
     */
    @Bean
    public ImageVlmDescriber imageVlmDescriber(VlmService vlmService) {
        return (content, descriptionPrompt, maxOutputTokens) -> {
            String prompt = descriptionPrompt == null || descriptionPrompt.isBlank()
                    ? "请描述这张图片的内容" : descriptionPrompt;
            String dataUrl = toDataUrl(content);
            return vlmService.describe(prompt, dataUrl);
        };
    }

    /**
     * 图片字节转 data URL（按魔数识别 MIME）。
     */
    static String toDataUrl(byte[] content) {
        String mime = detectMime(content);
        String base64 = Base64.getEncoder().encodeToString(content == null ? new byte[0] : content);
        return "data:" + mime + ";base64," + base64;
    }

    static String detectMime(byte[] content) {
        if (content == null || content.length == 0) {
            return "image/png";
        }
        if (content.length >= 8 && (content[0] & 0xFF) == 0x89 && content[1] == 0x50
                && content[2] == 0x4E && content[3] == 0x47) {
            return "image/png";
        }
        if (content.length >= 2 && (content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8) {
            return "image/jpeg";
        }
        if (content.length >= 4 && content[0] == 'G' && content[1] == 'I' && content[2] == 'F') {
            return "image/gif";
        }
        String head = new String(content, 0, Math.min(content.length, 256), StandardCharsets.UTF_8).trim();
        if (head.startsWith("<svg") || head.startsWith("<?xml") || head.startsWith("<SVG")) {
            return "image/svg+xml";
        }
        return "image/png";
    }
}
