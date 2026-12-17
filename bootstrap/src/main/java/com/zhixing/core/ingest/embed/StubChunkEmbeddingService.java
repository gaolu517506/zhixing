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

import java.nio.charset.StandardCharsets;
import java.util.List;

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.EmbeddedChunk;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 分块嵌入打桩集成（IA-4 未合流期）：产出维度正确的确定性伪向量
 * （以分块文本 SHA-256 字节确定性展开，同文本同向量，无随机源），
 * 保证链路可端到端验证；infra-ai embedding 合流后替换为真实嵌入实现。
 */
@Slf4j
@Configuration
public class StubChunkEmbeddingService {

    /** 打桩向量维度：与表列 vector(1536) 绑定 */
    public static final int DIMENSION = 1536;

    /**
     * 打桩 ChunkEmbeddingService Bean（确定性伪向量）。
     */
    @Bean
    public ChunkEmbeddingService chunkEmbeddingServiceStub() {
        return (drafts, collectionName) -> {
            log.info("STUB 嵌入 {} 个分块（collection={}，维度={}）", drafts.size(), collectionName, DIMENSION);
            return drafts.stream()
                    .map(draft -> EmbeddedChunk.builder()
                            .draft(draft)
                            .embedding(pseudoVector(draft.textForEmbedding()))
                            .build())
                    .toList();
        };
    }

    /**
     * 文本哈希确定性展开为 DIMENSION 维伪向量（无随机源）。
     */
    static float[] pseudoVector(String text) {
        byte[] bytes = (text == null ? "" : text).getBytes(StandardCharsets.UTF_8);
        float[] vector = new float[DIMENSION];
        for (int i = 0; i < DIMENSION; i++) {
            byte b = bytes[i % bytes.length];
            int mix = (b & 0xFF) * 31 + ((i * 131 + 17) & 0x7F);
            vector[i] = ((mix % 2001) - 1000) / 1000.0f;
        }
        return vector;
    }
}
