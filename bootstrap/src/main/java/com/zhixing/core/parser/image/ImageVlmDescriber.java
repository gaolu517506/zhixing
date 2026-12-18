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

/**
 * 图片 VLM 描述接口：输入图片字节与提示词，返回自包含知识文本；
 * 真实实现依赖 infra-ai vlm 能力，未合流期以打桩 Bean 提供。
 */
@FunctionalInterface
public interface ImageVlmDescriber {

    /**
     * 转写图片内容为知识文本。
     *
     * @param content          图片字节
     * @param descriptionPrompt 描述提示词
     * @param maxOutputTokens   输出上限
     */
    String describe(byte[] content, String descriptionPrompt, Integer maxOutputTokens);
}
