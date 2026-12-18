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
import com.zhixing.core.parser.model.CodeBlock;

import org.springframework.stereotype.Component;

/**
 * 代码分块器：代码块保持语义完整不切分（整块产出，即使超预算），
 * 语言标识并入块首。
 */
@Component
public class CodeChunker implements BlockChunker {

    @Override
    public boolean supports(Block.BlockType type) {
        return type == Block.BlockType.CODE;
    }

    @Override
    public List<ChunkDraft> chunk(Block block, ChunkContext context) {
        CodeBlock code = (CodeBlock) block;
        String language = code.getLanguage() == null || code.getLanguage().isBlank()
                ? "" : code.getLanguage() + "\n";
        String content = language + (code.getContent() == null ? "" : code.getContent());
        if (content.isBlank()) {
            return List.of();
        }
        return List.of(ChunkDraft.builder().content(content.strip()).metadata(context.metadata(0)).build());
    }
}
