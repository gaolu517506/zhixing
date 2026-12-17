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

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 图片解析装配：注册 ImageParseProperties 绑定；
 * ImageVlmDescriber 的真实 VLM 实现随 infra-ai 合流接入，未合流期由 StubImageVlmDescriber 打桩。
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
     * VLM 打桩实现：返回占位描述文本（结构完整、不外呼），
     * infra-ai 合流后替换为真实 VLM 客户端实现。
     */
    @Bean
    public ImageVlmDescriber stubImageVlmDescriber() {
        return (content, prompt, maxOutputTokens) ->
                "（图片内容待 VLM 服务接入后转写；本占位描述用于摄取链路验证。）";
    }
}
