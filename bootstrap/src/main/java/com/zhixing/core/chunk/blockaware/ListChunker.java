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
import com.zhixing.core.parser.model.ListBlock;

import org.springframework.stereotype.Component;

/**
 * 列表分块器：整块渲染；超预算时逐项打包（每项与项号一起保序产出）。
 */
@Component
public class ListChunker implements BlockChunker {

    private final ChunkPacker packer;

    public ListChunker(ChunkPacker packer) {
        this.packer = packer;
    }

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.LIST;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        ListBlock list = (ListBlock) block;
        List<ChunkDraft> drafts = packer.pack(list, context);
        if (drafts.size() > 1 && list.getItems() != null) {
            drafts = list.getItems().stream()
                    .filter(item -> !item.isBlank())
                    .map(item -> ChunkDraft.builder()
                            .content((Boolean.TRUE.equals(list.getOrdered()) ? "1. " : "- ") + item)
                            .metadata(context.metadata(0))
                            .build())
                    .toList();
        }
        return drafts;
    }
}
