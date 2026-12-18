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
 * 流水线节点类型：fetcher→parser→enhancer→enricher→chunker→indexer
 * （节点类型串与 JSON 契约小写值一致，解析大小写不敏感）。
 */
public enum IngestionNodeType {

    FETCHER,
    PARSER,
    ENHANCER,
    ENRICHER,
    CHUNKER,
    INDEXER;

    /**
     * 按契约 JSON 值解析（大小写不敏感）；未识别返回 null。
     */
    public static IngestionNodeType of(String raw) {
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
