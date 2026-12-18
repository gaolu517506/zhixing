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

package com.zhixing.core.parser.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 解析块基类：文档经解析器结构化后的最小语义单元（段落/标题/列表/表格/代码/图片），
 * 具体类型以 {@link BlockType} 标识，blockaware 分块按类型分发。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public abstract class Block {

    /** 块类型 */
    private BlockType type;

    /** 溯源信息 */
    private Provenance provenance;

    /** 块类型枚举 */
    public enum BlockType {
        PARAGRAPH, HEADING, LIST, TABLE, HTML_TABLE, CODE, IMAGE
    }
}
