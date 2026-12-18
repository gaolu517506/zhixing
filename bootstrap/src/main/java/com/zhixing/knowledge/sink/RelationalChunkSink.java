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

package com.zhixing.knowledge.sink;

import java.util.List;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.ingest.sink.ChunkSink;
import com.zhixing.knowledge.dao.entity.KnowledgeChunkDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 关系分块落库端：先清旧（按 docId 物理清理旧分块行）后写入，
 * content_hash/char_count/token_count 由内容派生（哈希/字符数/空白切词数）。
 */
@Component
@RequiredArgsConstructor
public class RelationalChunkSink implements ChunkSink {

    private final KnowledgeChunkMapper chunkMapper;

    @Override
    public int write(List<Chunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return 0;
        }
        ChunkMetadata metadata = chunks.get(0).getMetadata();
        chunkMapper.delete(com.baomidou.mybatisplus.core.toolkit.Wrappers.<KnowledgeChunkDO>lambdaQuery()
                .eq(KnowledgeChunkDO::getDocId, metadata.getDocId()));
        for (Chunk chunk : chunks) {
            chunkMapper.insert(KnowledgeChunkDO.builder()
                    .kbId(metadata.getKbId())
                    .docId(metadata.getDocId())
                    .chunkIndex(chunk.getMetadata().getChunkIndex())
                    .content(chunk.getContent())
                    .contentHash(contentHash(chunk.getContent()))
                    .charCount(chunk.getContent() == null ? 0 : chunk.getContent().length())
                    .tokenCount(tokenCount(chunk.getContent()))
                    .embeddingText(chunk.getContent())
                    .enabled(1)
                    .createdBy("system")
                    .build());
        }
        return chunks.size();
    }

    private String contentHash(String content) {
        return cn.hutool.crypto.digest.DigestUtil.sha256Hex(content == null ? "" : content);
    }

    private int tokenCount(String content) {
        if (content == null || content.isBlank()) {
            return 0;
        }
        return content.split("\\s+").length;
    }
}
