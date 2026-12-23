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

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 摄取来源类型（契约 JSON 值小写 file/url/feishu，endpoints.md §10.2；
 * ST-7 DocumentSourceRequest 认领的必要配套：type 字段按契约 JSON 值序列化）。
 */
public enum SourceType {

    FILE,
    URL,
    FEISHU;

    /**
     * 契约 JSON 值（小写）。
     */
    @JsonValue
    public String lower() {
        return name().toLowerCase();
    }

    /**
     * 按契约 JSON 值解析（大小写不敏感）；未识别抛 IllegalArgumentException，
     * 经 @JsonCreator 由 Jackson 转为请求体不可读错误。
     */
    @JsonCreator
    public static SourceType of(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("来源类型不能为空");
        }
        try {
            return valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("未知来源类型: " + raw);
        }
    }
}
