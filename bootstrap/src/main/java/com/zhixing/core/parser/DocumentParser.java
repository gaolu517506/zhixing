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

import com.zhixing.core.parser.model.ParsedDocument;

/**
 * 文档解析器契约：把原始字节解析为结构化 {@link ParsedDocument}；
 * 实现按 supports 声明可处理的文件类型，由 ParserRegistry 分发。
 */
public interface DocumentParser {

    /**
     * 是否支持该文件类型（小写扩展名）。
     */
    boolean supports(String fileType);

    /**
     * 解析文档字节为结构化块序列；解析失败抛 RuntimeException 由摄取内核转 failed。
     *
     * @param fileName 原始文件名（含扩展名，供格式判定）
     * @param content  文档字节
     */
    ParsedDocument parse(String fileName, byte[] content);
}
