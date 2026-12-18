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

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 图片 VLM 真实适配器测试：打桩 VlmService 验证 data URL 构造（PNG/JPEG/SVG 魔数）与提示词透传。
 */
class ImageVlmDescriberTest {

    @Test
    void describeBuildsDataUrlAndPassesPrompt() {
        AtomicReference<String> capturedPrompt = new AtomicReference<>();
        AtomicReference<String> capturedUrl = new AtomicReference<>();
        ImageVlmDescriber describer = new ImageParserConfiguration().imageVlmDescriber((prompt, imageUrl) -> {
            capturedPrompt.set(prompt);
            capturedUrl.set(imageUrl);
            return "图生文结果";
        });

        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};
        String result = describer.describe(png, "描述提示词", 4096);

        assertThat(result).isEqualTo("图生文结果");
        assertThat(capturedPrompt.get()).isEqualTo("描述提示词");
        assertThat(capturedUrl.get()).startsWith("data:image/png;base64,");
        assertThat(capturedUrl.get()).isEqualTo("data:image/png;base64," + java.util.Base64.getEncoder().encodeToString(png));
    }

    @Test
    void mimeDetectionAndBlankPromptFallback() {
        assertThat(ImageParserConfiguration.detectMime(new byte[] {(byte) 0xFF, (byte) 0xD8, 1})).isEqualTo("image/jpeg");
        assertThat(ImageParserConfiguration.detectMime("<svg xmlns=\"x\"></svg>".getBytes())).isEqualTo("image/svg+xml");
        assertThat(ImageParserConfiguration.detectMime("GIF89a".getBytes())).isEqualTo("image/gif");

        AtomicReference<String> capturedPrompt = new AtomicReference<>();
        ImageVlmDescriber describer = new ImageParserConfiguration().imageVlmDescriber((prompt, imageUrl) -> {
            capturedPrompt.set(prompt);
            return "ok";
        });
        describer.describe(new byte[] {1}, "  ", null);
        assertThat(capturedPrompt.get()).isEqualTo("请描述这张图片的内容");
    }
}
