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

import com.zhixing.ingestion.domain.enums.ChunkEnrichType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Enricher 节点配置：按分块做元信息增强（关键词/摘要/问题生成任务列表）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnricherSettings {

    /** 模型候选 ID */
    private String modelId;

    /** 分块增强任务列表 */
    @Builder.Default
    private List<Task> tasks = new ArrayList<>();

    /**
     * 分块增强任务项。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Task {

        /** 增强类型 */
        private ChunkEnrichType type;

        /** 系统提示词 */
        private String systemPrompt;

        /** 用户提示词模板（含 {{chunk}} 占位符） */
        private String userPromptTemplate;
    }
}
