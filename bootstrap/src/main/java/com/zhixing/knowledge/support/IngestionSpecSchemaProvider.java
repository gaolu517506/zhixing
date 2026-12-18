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

package com.zhixing.knowledge.support;

import java.util.List;

import com.zhixing.knowledge.controller.vo.IngestionSpecSchemaVO;

import org.springframework.stereotype.Component;

/**
 * 摄取配置动态表单 schema 提供器（endpoints.md §5.2 #1）：档位选项、档位区分扩展名、
 * 分块预算字段与整文档不分块哨兵值。
 */
@Component
public class IngestionSpecSchemaProvider {

    public IngestionSpecSchemaVO schema() {
        return IngestionSpecSchemaVO.builder()
                .parseProfileLabel("parseProfile")
                .parseProfiles(List.of(
                        new IngestionSpecSchemaVO.Option("standard", "标准", "快速解析，适合常规文档"),
                        new IngestionSpecSchemaVO.Option("advanced", "高精度", "表格/公式/版面还原"),
                        new IngestionSpecSchemaVO.Option("ocr", "扫描件 OCR", "图片型文档识别")))
                .parseProfileExtensions(List.of("pdf", "doc", "docx", "ppt", "pptx"))
                .budgetFields(List.of(
                        budget("maxChars", "单块最大字符数", 1000, 100, 8000, 300, 2000),
                        budget("overlap", "相邻块重叠字符数", 128, 0, 1024, 0, 256)))
                .wholeDocumentSentinel(-1)
                .build();
    }

    private IngestionSpecSchemaVO.BudgetField budget(String key, String label, int defaultValue,
                                                     int min, int max, int recMin, int recMax) {
        return new IngestionSpecSchemaVO.BudgetField(key, label, defaultValue, min, max, recMin, recMax, null, null);
    }
}
