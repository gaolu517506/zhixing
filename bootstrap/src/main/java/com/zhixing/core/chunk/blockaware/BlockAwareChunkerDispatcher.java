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

package com.zhixing.core.chunk.blockaware;

import java.util.List;

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.parser.model.Block;
import com.zhixing.core.parser.model.ParsedDocument;

import org.springframework.stereotype.Component;

/**
 * 块感知分块分发器：按块类型在注册的分块器中选中第一个 supports 命中的实现；
 * 未命中类型抛 IllegalStateException（不静默丢块）。
 */
@Component
public class BlockAwareChunkerDispatcher {

    private final List<BlockChunker> chunkers;

    public BlockAwareChunkerDispatcher(List<BlockChunker> chunkers) {
        this.chunkers = chunkers;
    }

    /**
     * 对单个块分块。
     */
    public List<ChunkDraft> dispatch(Block block, ChunkContext context) {
        return chunkers.stream()
                .filter(chunker -> chunker.supports(block.getType()))
                .findFirst()
                .map(chunker -> chunker.chunk(block, context))
                .orElseThrow(() -> new IllegalStateException("未注册的分块器类型: " + block.getType()));
    }

    /**
     * 对解析产物全量分块（保持块序，chunkIndex 由 ChunkAssembler 统一编号）。
     */
    public List<ChunkDraft> dispatch(ParsedDocument document, ChunkContext context) {
        List<ChunkDraft> drafts = new java.util.ArrayList<>();
        for (Block block : document.getBlocks()) {
            drafts.addAll(dispatch(block, context));
        }
        return drafts;
    }
}
