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
 * 多模态资产引用：文档中抽出的图片等资源的存储定位与元数据。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssetRef {

    /** 原文中的图片地址或引用文本 */
    private String sourceUrl;

    /** 资产存储路径（对象存储 key 或本地路径） */
    private String storagePath;

    /** MIME 类型 */
    private String mimeType;
}
