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
import com.zhixing.core.parser.model.HtmlTableBlock;

import org.springframework.stereotype.Component;

/**
 * HTML 表格分块器：复杂表格（rowspan/colspan/&lt;br&gt;）原样 HTML 整块产出，
 * 不拆分不转写——回答端依赖完整 HTML 结构渲染。
 */
@Component
public class HtmlTableChunker implements BlockChunker {

    private final ChunkPacker packer;

    public HtmlTableChunker(ChunkPacker packer) {
        this.packer = packer;
    }

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.HTML_TABLE;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        return packer.packWhole(block, context);
    }
}
