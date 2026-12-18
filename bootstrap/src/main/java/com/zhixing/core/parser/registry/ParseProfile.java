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

package com.zhixing.core.parser.registry;

/**
 * 解析档位：文档级摄取配置（ingestionSpec.parseProfile）的取值域，
 * 档位决定解析器对 pdf/word 等格式的精度与成本取舍；其余格式档位无区别。
 */
public enum ParseProfile {

    /** 标准档：Tika 快速解析 */
    STANDARD,

    /** 高精度档：MinerU SaaS 解析（表格/公式/版面还原） */
    ADVANCED,

    /** OCR 档：扫描件走图片解析链 */
    OCR,

    /** 整文档不分块哨兵档 */
    WHOLE
}
