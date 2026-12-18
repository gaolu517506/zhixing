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

package com.zhixing.knowledge.controller.vo;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 摄取配置动态表单 schema VO（endpoints.md §5.2 #1）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionSpecSchemaVO {

    private String parseProfileLabel;

    private List<Option> parseProfiles;

    private List<String> parseProfileExtensions;

    private List<BudgetField> budgetFields;

    private Integer wholeDocumentSentinel;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Option {

        private String value;

        private String label;

        private String hint;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class BudgetField {

        private String key;

        private String label;

        private Integer defaultValue;

        private Integer min;

        private Integer max;

        private Integer recommendedMin;

        private Integer recommendedMax;

        private String hint;

        private String detail;
    }
}
