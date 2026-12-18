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

package com.zhixing.core.ingest.embed;

import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.infra.embedding.EmbeddingService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * 分块嵌入真实实现（ST-6 收尾替换打桩）：经 infra-ai EmbeddingService 批量嵌入，
 * 按 drafts 保序取 textForEmbedding() → embedBatch → EmbeddedChunk（维度断言由
 * RoutingEmbeddingService 承担，1536 维契约）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class InfraChunkEmbeddingService implements ChunkEmbeddingService {

    private final EmbeddingService embeddingService;

    @Override
    public List<EmbeddedChunk> embed(List<ChunkDraft> drafts, String collectionName) {
        if (drafts == null || drafts.isEmpty()) {
            return List.of();
        }
        List<String> texts = drafts.stream().map(ChunkDraft::textForEmbedding).toList();
        List<float[]> vectors = embeddingService.embedBatch(texts);
        if (vectors == null || vectors.size() != drafts.size()) {
            throw new IllegalStateException("嵌入批次数量与分块数量不一致: drafts=" + drafts.size()
                    + " vectors=" + (vectors == null ? "null" : vectors.size()));
        }
        List<EmbeddedChunk> result = new ArrayList<>(drafts.size());
        for (int i = 0; i < drafts.size(); i++) {
            result.add(EmbeddedChunk.builder()
                    .draft(drafts.get(i))
                    .embedding(vectors.get(i))
                    .build());
        }
        log.info("真实嵌入 {} 个分块（collection={}，维度={}）", drafts.size(), collectionName,
                embeddingService.dimension());
        return result;
    }
}
