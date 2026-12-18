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

package com.zhixing.ingestion.domain.enums;

/**
 * Enricher 节点对分块的增强类型（chunk 级元信息补全）。
 */
public enum ChunkEnrichType {

    /** 关键词提取 */
    KEYWORDS,

    /** 自动摘要 */
    SUMMARY,

    /** 问题生成（为分块生成可检索问题） */
    QUESTIONS;

    /**
     * 按契约 JSON 值解析（大小写不敏感）；未识别返回 null。
     */
    public static ChunkEnrichType of(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
