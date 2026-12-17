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

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 图片解析配置（rag.image-parse.*）：VLM 描述提示词与输出上限。
 */
@Data
@ConfigurationProperties(prefix = "rag.image-parse")
public class ImageParseProperties {

    /** 图生文描述提示词 */
    private String descriptionPrompt;

    /** 描述输出最大 token 数 */
    private Integer maxOutputTokens = 4096;
}
