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
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.infra.embedding.EmbeddingService;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 真实分块嵌入适配器测试：桩 EmbeddingService 验证批量入参与保序映射、textForEmbedding 优先、空集直通。
 */
class InfraChunkEmbeddingServiceTest {

    @Test
    void embedBatchPreservesOrderAndUsesTextForEmbedding() {
        List<String> captured = new ArrayList<>();
        EmbeddingService stub = new EmbeddingService() {
            @Override
            public int dimension() {
                return 1536;
            }

            @Override
            public float[] embed(String text) {
                return new float[] {text.length()};
            }

            @Override
            public List<float[]> embedBatch(List<String> texts) {
                captured.addAll(texts);
                List<float[]> result = new ArrayList<>();
                for (int i = 0; i < texts.size(); i++) {
                    result.add(new float[] {i, texts.get(i).length()});
                }
                return result;
            }
        };
        ChunkDraft first = ChunkDraft.builder()
                .content("正文A")
                .embeddingText("嵌入文本A-加长")
                .metadata(ChunkMetadata.builder().chunkIndex(0).build())
                .build();
        ChunkDraft second = ChunkDraft.builder()
                .content("正文B")
                .metadata(ChunkMetadata.builder().chunkIndex(1).build())
                .build();

        InfraChunkEmbeddingService service = new InfraChunkEmbeddingService(stub);
        List<EmbeddedChunk> embedded = service.embed(List.of(first, second), "col-x");

        assertThat(captured).containsExactly("嵌入文本A-加长", "正文B");
        assertThat(embedded).hasSize(2);
        assertThat(embedded.get(0).getDraft()).isSameAs(first);
        assertThat(embedded.get(0).getEmbedding()).containsExactly(0f, 8f);
        assertThat(embedded.get(1).getDraft()).isSameAs(second);
        assertThat(embedded.get(1).getEmbedding()).containsExactly(1f, 3f);
    }

    @Test
    void emptyDraftsReturnEmptyWithoutCallingEmbedding() {
        EmbeddingService failing = new EmbeddingService() {
            @Override
            public int dimension() {
                throw new AssertionError("不应调用");
            }

            @Override
            public float[] embed(String text) {
                throw new AssertionError("不应调用");
            }

            @Override
            public List<float[]> embedBatch(List<String> texts) {
                throw new AssertionError("不应调用");
            }
        };
        InfraChunkEmbeddingService service = new InfraChunkEmbeddingService(failing);
        assertThat(service.embed(List.of(), "c")).isEmpty();
        assertThat(service.embed(null, "c")).isEmpty();
    }
}
