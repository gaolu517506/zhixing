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

/**
 * 解析器类型：与文件格式一一对应的解析实现标识（ParserRegistry 分发依据）。
 */
public enum ParserType {

    /** Markdown 结构化解析 */
    MARKDOWN,

    /** 纯文本直读 */
    TEXT,

    /** CSV 结构化解析 */
    CSV,

    /** Tika 通用解析（pdf/docx/ppt 等二进制格式） */
    TIKA,

    /** Excel 表格解析 */
    EXCEL,

    /** 图片 VLM 解析 */
    IMAGE,

    /** MinerU SaaS 解析（pdf/word/ppt 高精度） */
    MINERU
}
