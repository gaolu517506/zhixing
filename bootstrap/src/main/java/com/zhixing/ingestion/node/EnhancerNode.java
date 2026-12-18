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

package com.zhixing.ingestion.node;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.infra.chat.LLMService;
import com.zhixing.infra.chat.OpenAIStyleSseParser;
import com.zhixing.infra.chat.StreamCallback;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.settings.EnhancerSettings;
import com.zhixing.ingestion.prompt.EnhancerPromptManager;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * Enhancer 节点：对全文做 AI 增强（附录 D：settings.modelId + tasks[{type,systemPrompt,userPromptTemplate}]），
 * 任务串行执行（后一任务输入为前一任务输出），结果写入 document.enhancedText；
 * LLM 调用经 infra-ai LLMService 流式接口同步聚合（真实调用，120s 超时）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnhancerNode extends IngestionNode {

    private final LLMService llmService;
    private final EnhancerPromptManager promptManager;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.ENHANCER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        EnhancerSettings settings = bindSettings(config);
        String text = context.getDocument().effectiveText();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("Enhancer 节点缺少输入文本（请先经 Parser 节点解析）");
        }
        int taskCount = 0;
        if (settings.getTasks() != null) {
            for (EnhancerSettings.Task task : settings.getTasks()) {
                String system = promptManager.systemPrompt(task);
                String user = promptManager.renderUserPrompt(task, text);
                text = chat(modelHint(settings), system, user);
                taskCount++;
            }
        }
        context.getDocument().setEnhancedText(text);
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("modelId", settings.getModelId());
        output.put("taskCount", taskCount);
        output.put("enhancedChars", text.length());
        return output;
    }

    /**
     * 设置 JSON Map 绑定为 EnhancerSettings（未知字段忽略）。
     */
    static EnhancerSettings bindSettings(NodeConfig config) {
        Map<String, Object> settings = config.getSettings();
        if (settings == null || settings.isEmpty()) {
            return EnhancerSettings.builder().build();
        }
        return JSONUtil.toBean(JSONUtil.toJsonStr(settings), EnhancerSettings.class);
    }

    private String modelHint(EnhancerSettings settings) {
        return settings.getModelId();
    }

    /**
     * LLM 流式调用同步聚合：收集 contentDelta 直至流收尾（子类/Enricher 复用）。
     */
    public String chat(String modelId, String systemPrompt, String userPrompt) {
        ChatRequest request = ChatRequest.builder()
                .messages(java.util.List.of(system(systemPrompt), user(userPrompt)))
                .build();
        CompletableFuture<String> future = new CompletableFuture<>();
        StringBuilder buffer = new StringBuilder();
        llmService.stream(request, new StreamCallback() {
            @Override
            public void onOpen() {
                // 流已建立
            }

            @Override
            public void onChunk(OpenAIStyleSseParser.Chunk chunk) {
                if (chunk != null && chunk.getContentDelta() != null) {
                    buffer.append(chunk.getContentDelta());
                }
            }

            @Override
            public void onComplete() {
                future.complete(buffer.toString());
            }

            @Override
            public void onCancelled() {
                future.completeExceptionally(new IllegalStateException("LLM 流被取消"));
            }

            @Override
            public void onError(Throwable error) {
                future.completeExceptionally(error == null ? new IllegalStateException("LLM 流错误") : error);
            }
        });
        try {
            return future.get(120, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new IllegalStateException("LLM 增强调用失败(modelId=" + modelId + "): " + ex.getMessage(), ex);
        }
    }

    private ChatMessage system(String content) {
        ChatMessage message = new ChatMessage();
        message.setRole(ChatMessage.Role.SYSTEM);
        message.setContent(content);
        return message;
    }

    private ChatMessage user(String content) {
        ChatMessage message = new ChatMessage();
        message.setRole(ChatMessage.Role.USER);
        message.setContent(content);
        return message;
    }
}
