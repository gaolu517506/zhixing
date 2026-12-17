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
import com.zhixing.core.parser.model.HeadingBlock;

import org.springframework.stereotype.Component;

/**
 * 标题分块器：标题不单独成块——更新上下文路径后产出空草稿序列，
 * 标题文本经 HeadingHandler 记入后续块的 headingPath 元数据（同标题聚拢语义）。
 */
@Component
public class HeadingChunker implements BlockChunker {

    private final HeadingHandler headingHandler;

    public HeadingChunker(HeadingHandler headingHandler) {
        this.headingHandler = headingHandler;
    }

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.HEADING;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        context.setHeadingPath(headingHandler.onHeading((HeadingBlock) block));
        return List.of();
    }
}
