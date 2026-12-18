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
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 解析产物溯源信息：记录块在原文档中的位置证据（页码、章节路径），
 * 供来源面板与 chunk metadata 引用。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Provenance {

    /** 所在页码（从 1 起；无页概念的格式为 null） */
    private Integer page;

    /** 章节路径（如 「第一章 / 1.2 节」） */
    private String sectionPath;
}
