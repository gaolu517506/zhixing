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

import com.zhixing.ingestion.domain.enums.EnhanceType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Enhancer 节点配置（附录 D：modelId + tasks[{type, systemPrompt, userPromptTemplate}]）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EnhancerSettings {

    /** 模型候选 ID（如 qwen-plus） */
    private String modelId;

    /** 增强任务列表（按序执行） */
    @Builder.Default
    private List<Task> tasks = new ArrayList<>();

    /**
     * 增强任务项。
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Task {

        /** 任务类型（context_enhance） */
        private EnhanceType type;

        /** 系统提示词 */
        private String systemPrompt;

        /** 用户提示词模板（含 {{text}} 占位符） */
        private String userPromptTemplate;
    }
}
