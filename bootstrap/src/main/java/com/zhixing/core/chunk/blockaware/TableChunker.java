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
import com.zhixing.core.parser.model.TableBlock;

import org.springframework.stereotype.Component;

/**
 * 表格分块器：结构化表格整体成块（Markdown 管道渲染保行结构，不拆行），
 * 嵌入文本附章节路径与表头摘要增强检索召回。
 */
@Component
public class TableChunker implements BlockChunker {

    private final ChunkPacker packer;

    public TableChunker(ChunkPacker packer) {
        this.packer = packer;
    }

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.TABLE;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        TableBlock table = (TableBlock) block;
        List<ChunkDraft> drafts = packer.packWhole(table, context);
        if (drafts.isEmpty()) {
            return drafts;
        }
        ChunkDraft draft = drafts.get(0);
        String summary = buildSummary(table, context);
        if (!summary.isBlank()) {
            draft.setEmbeddingText(summary + "\n" + draft.getContent());
        }
        return drafts;
    }

    private String buildSummary(TableBlock table, ChunkContext context) {
        StringBuilder sb = new StringBuilder();
        if (context.getHeadingPath() != null && !context.getHeadingPath().isBlank()) {
            sb.append(context.getHeadingPath());
        }
        if (table.getHeader() != null && !table.getHeader().isEmpty()) {
            if (!sb.isEmpty()) {
                sb.append(" / ");
            }
            sb.append("表头: ").append(String.join(" | ", table.getHeader()));
        }
        return sb.toString();
    }
}
