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

import java.util.ArrayList;
import java.util.List;

import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.text.TextSplitter;
import com.zhixing.core.parser.BlockTextRenderer;
import com.zhixing.core.parser.model.Block;

import org.springframework.stereotype.Component;

/**
 * 分块打包器：把渲染文本按预算打包为草稿（超预算走 TextSplitter），
 * 各 chunker 共用的收尾逻辑。
 */
@Component
public class ChunkPacker {

    private final TextSplitter textSplitter;

    public ChunkPacker(TextSplitter textSplitter) {
        this.textSplitter = textSplitter;
    }

    /**
     * 按预算打包单块文本为草稿序列（chunkIndex 由 Assembler 统一改写）。
     */
    public List<ChunkDraft> pack(Block block, ChunkContext context) {
        String text = BlockTextRenderer.render(block);
        if (text.isBlank()) {
            return List.of();
        }
        ChunkBudget budget = ChunkBudget.orDefault(context.getBudget());
        int maxChars = budget.getMaxChars() == null ? 1000 : budget.getMaxChars();
        List<ChunkDraft> drafts = new ArrayList<>();
        for (String piece : textSplitter.split(text, maxChars, budget.getOverlap() == null ? 0 : budget.getOverlap())) {
            drafts.add(ChunkDraft.builder().content(piece).metadata(context.metadata(0)).build());
        }
        return drafts;
    }

    /**
     * 不切分打包（代码/HTML 表格等整块语义），仅返回单草稿。
     */
    public List<ChunkDraft> packWhole(Block block, ChunkContext context) {
        String text = BlockTextRenderer.render(block);
        if (text.isBlank()) {
            return List.of();
        }
        return List.of(ChunkDraft.builder().content(text).metadata(context.metadata(0)).build());
    }
}
