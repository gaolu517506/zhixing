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

package com.zhixing.ingestion.domain.settings;

import java.util.ArrayList;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Parser 节点配置（附录 D：settings.rules[].mimeType 等解析规则）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ParserSettings {

    /** 解析规则列表（按 mimeType 命中） */
    @Builder.Default
    private List<Rule> rules = new ArrayList<>();

    /** 解析档位（可空，默认 standard） */
    private String parseProfile;

    /**
     * 解析规则项。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Rule {

        /** MIME 类型或简写（PDF/DOCX/...） */
        private String mimeType;

        /** 指定解析档位（可空） */
        private String parseProfile;
    }
}
