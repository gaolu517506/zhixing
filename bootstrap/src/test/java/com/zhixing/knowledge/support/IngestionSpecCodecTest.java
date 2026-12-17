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

import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.ingest.IngestionSpec;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 摄取配置编解码矩阵：往返、null/空白/非法 JSON 容错、默认预算兜底语义。
 */
class IngestionSpecCodecTest {

    @Test
    @DisplayName("编码解码往返字段还原")
    void roundTrip() {
        IngestionSpec spec = IngestionSpec.builder()
                .parseProfile("advanced")
                .chunkBudget(ChunkBudget.builder().maxChars(512).overlap(64).build())
                .build();
        String json = IngestionSpecCodec.encode(spec);
        IngestionSpec decoded = IngestionSpecCodec.decode(json);
        assertThat(decoded).isNotNull();
        assertThat(decoded.getParseProfile()).isEqualTo("advanced");
        assertThat(decoded.getChunkBudget().getMaxChars()).isEqualTo(512);
        assertThat(decoded.getChunkBudget().getOverlap()).isEqualTo(64);
    }

    @Test
    @DisplayName("null / 空串 / 空白解码返回 null")
    void blankReturnsNull() {
        assertThat(IngestionSpecCodec.decode(null)).isNull();
        assertThat(IngestionSpecCodec.decode("")).isNull();
        assertThat(IngestionSpecCodec.decode("   ")).isNull();
    }

    @Test
    @DisplayName("非法 JSON 解码返回 null 不抛（调用方回退默认预算）")
    void invalidJsonReturnsNull() {
        assertThat(IngestionSpecCodec.decode("not-json{")).isNull();
    }

    @Test
    @DisplayName("null 编码返回 null")
    void encodeNull() {
        assertThat(IngestionSpecCodec.encode(null)).isNull();
    }

    @Test
    @DisplayName("解码后预算缺失回退默认（调用侧语义演练）")
    void decodeFallbackToDefaults() {
        IngestionSpec spec = IngestionSpecCodec.decode("{\"parseProfile\":\"STANDARD\"}");
        com.zhixing.core.chunk.model.ChunkBudget budget = ChunkBudget.orDefault(
                spec == null ? null : spec.getChunkBudget());
        assertThat(budget.getMaxChars()).isEqualTo(1000);
        assertThat(budget.getOverlap()).isEqualTo(128);
    }
}
