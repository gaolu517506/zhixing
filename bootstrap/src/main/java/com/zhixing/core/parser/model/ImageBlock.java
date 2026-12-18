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
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 图片块：图片引用与相邻文字；分块时与紧邻文字一并带出（图文一体）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class ImageBlock extends Block {

    /** 图片描述（alt 文本，可空） */
    private String alt;

    /** 资产引用 */
    private AssetRef asset;

    public ImageBlock(Provenance provenance, String alt, AssetRef asset) {
        super(BlockType.IMAGE, provenance);
        this.alt = alt;
        this.asset = asset;
    }
}
