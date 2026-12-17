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

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 解析产物：一份文档经解析器输出的结构化块序列与资产列表，
 * 是 blockaware 分块的唯一输入。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParsedDocument {

    /** 文档名 */
    private String docName;

    /** 文件类型（扩展名小写） */
    private String fileType;

    /** 结构化块序列（保持原文顺序） */
    private List<Block> blocks;

    /** 抽出的多模态资产 */
    private List<AssetRef> assets;
}
