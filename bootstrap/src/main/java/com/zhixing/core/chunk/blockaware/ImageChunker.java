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
import com.zhixing.core.parser.model.ImageBlock;

import org.springframework.stereotype.Component;

/**
 * 图片分块器：alt 描述 + 图片引用成块（图文一体语义——图片与相邻文字一并带出），
 * 引用保留原文 Markdown 形态 ![alt](url)。
 */
@Component
public class ImageChunker implements BlockChunker {

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.IMAGE;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        ImageBlock image = (ImageBlock) block;
        if (image.getAsset() == null || image.getAsset().getSourceUrl() == null) {
            return List.of();
        }
        String alt = image.getAlt() == null ? "" : image.getAlt();
        String content = alt + "\n![" + alt + "](" + image.getAsset().getSourceUrl() + ")";
        return List.of(ChunkDraft.builder().content(content.strip()).metadata(context.metadata(0)).build());
    }
}
