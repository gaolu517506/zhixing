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
 * Enhancer 节点任务类型：对文档全文做 AI 增强（context_enhance = 排版与结构修复，
 * 附录 D enhancer settings.tasks[].type 的契约取值）。
 */
public enum EnhanceType {

    CONTEXT_ENHANCE;

    /**
     * 按契约 JSON 值解析（大小写不敏感）；未识别返回 null。
     */
    public static EnhanceType of(String raw) {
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
