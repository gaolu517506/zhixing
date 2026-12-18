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

package com.zhixing.ingestion.domain.context;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 流水线内的结构化文档：原始文本 + 增强后文本（enhancer 产出）+
 * 解析块序列（parser 产出，供 chunker 复用）与元数据。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StructuredDocument {

    /** 初始/解析文本 */
    private String rawText;

    /** 增强后文本（enhancer 任务产出；未启用时为 null） */
    private String enhancedText;

    /** 原始字节（fetcher 产出） */
    private byte[] rawBytes;

    /** 文件名 */
    private String fileName;

    /** 文件类型（小写扩展名） */
    private String fileType;

    /** 解析产物块列表（parser 产出） */
    @Builder.Default
    private List<com.zhixing.core.parser.model.Block> blocks = new ArrayList<>();

    /** 扩展元数据（任务 metadata 透传） */
    private java.util.Map<String, Object> metadata;

    /**
     * 当前有效文本：增强文本优先，回退原始文本。
     */
    public String effectiveText() {
        if (enhancedText != null && !enhancedText.isBlank()) {
            return enhancedText;
        }
        return rawText == null ? "" : rawText;
    }
}
