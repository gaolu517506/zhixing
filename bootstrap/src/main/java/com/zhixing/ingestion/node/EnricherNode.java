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

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.infra.chat.LLMService;
import com.zhixing.infra.chat.OpenAIStyleSseParser;
import com.zhixing.infra.chat.StreamCallback;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.settings.EnricherSettings;
import com.zhixing.ingestion.prompt.EnricherPromptManager;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * Enricher 节点：对分块做 AI 元信息增强（关键词/摘要/问题生成任务），
 * 增强文本追加到 embeddingText（嵌入时带上增强信息，原 content 保持不变）；
 * tasks 为空时直通。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnricherNode extends IngestionNode {

    private final LLMService llmService;
    private final EnricherPromptManager promptManager;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.ENRICHER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        EnricherSettings settings = bindSettings(config);
        int enriched = 0;
        if (context.getChunks() != null && settings.getTasks() != null
                && !settings.getTasks().isEmpty()) {
            for (ChunkDraft chunk : context.getChunks()) {
                StringBuilder enrichedText = new StringBuilder(chunk.getContent() == null ? "" : chunk.getContent());
                for (EnricherSettings.Task task : settings.getTasks()) {
                    String user = promptManager.renderUserPrompt(task, chunk.getContent());
                    enrichedText.append("\n\n").append(chat(promptManager.systemPrompt(task), user));
                }
                chunk.setEmbeddingText(enrichedText.toString());
                enriched++;
            }
        }
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("modelId", settings.getModelId());
        output.put("taskCount", settings.getTasks() == null ? 0 : settings.getTasks().size());
        output.put("enrichedChunks", enriched);
        return output;
    }

    private EnricherSettings bindSettings(NodeConfig config) {
        Map<String, Object> settings = config.getSettings();
        if (settings == null || settings.isEmpty()) {
            return EnricherSettings.builder().build();
        }
        return JSONUtil.toBean(JSONUtil.toJsonStr(settings), EnricherSettings.class);
    }

    private String chat(String systemPrompt, String userPrompt) {
        ChatRequest request = ChatRequest.builder()
                .messages(java.util.List.of(message(ChatMessage.Role.SYSTEM, systemPrompt),
                        message(ChatMessage.Role.USER, userPrompt)))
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
            throw new IllegalStateException("LLM 分块增强调用失败: " + ex.getMessage(), ex);
        }
    }

    private ChatMessage message(ChatMessage.Role role, String content) {
        ChatMessage message = new ChatMessage();
        message.setRole(role);
        message.setContent(content);
        return message;
    }
}
