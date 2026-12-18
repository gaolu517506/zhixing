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

package com.zhixing.ingestion.prompt;

import java.util.Map;

import com.zhixing.ingestion.domain.settings.EnhancerSettings;
import com.zhixing.ingestion.util.PromptTemplateRenderer;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Enhancer 提示词管理：从 EnhancerSettings 的 Task 生成系统/用户提示词
 * （userPromptTemplate 的 {{text}} 占位符注入文档文本）。
 */
@Component
@RequiredArgsConstructor
public class EnhancerPromptManager {

    private final PromptTemplateRenderer templateRenderer;

    /**
     * 渲染用户提示词（{{text}} 注入）。
     */
    public String renderUserPrompt(EnhancerSettings.Task task, String text) {
        String template = task.getUserPromptTemplate() == null ? "{{text}}" : task.getUserPromptTemplate();
        return templateRenderer.render(template, Map.of("text", text == null ? "" : text));
    }

    /**
     * 取系统提示词（null 安全）。
     */
    public String systemPrompt(EnhancerSettings.Task task) {
        return task.getSystemPrompt() == null ? "" : task.getSystemPrompt();
    }
}
