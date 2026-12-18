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

package com.zhixing.core.chunk;

import java.util.List;

import com.zhixing.core.chunk.blockaware.BlockAwareChunkerDispatcher;
import com.zhixing.core.chunk.blockaware.ChunkContext;
import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.ChunkAssembler;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.registry.ParseProfile;

import org.springframework.stereotype.Component;

/**
 * 分块服务入口：解析产物 + 预算 → 编号定稿的草稿序列；
 * WHOLE 哨兵档整文档单块（不分块）。
 */
@Component
public class ChunkingService {

    private final BlockAwareChunkerDispatcher dispatcher;
    private final ChunkAssembler assembler;
    private final com.zhixing.core.chunk.blockaware.HeadingHandler headingHandler;

    public ChunkingService(BlockAwareChunkerDispatcher dispatcher, ChunkAssembler assembler,
                           com.zhixing.core.chunk.blockaware.HeadingHandler headingHandler) {
        this.dispatcher = dispatcher;
        this.assembler = assembler;
        this.headingHandler = headingHandler;
    }

    /**
     * 对解析产物分块。
     *
     * @param document       解析产物
     * @param context        分块上下文（预算/定位/初始章节路径）
     * @param profile        解析档位（WHOLE 档整文档单块）
     */
    public List<ChunkDraft> chunk(ParsedDocument document, ChunkContext context, ParseProfile profile) {
        headingHandler.reset();
        if (profile == ParseProfile.WHOLE) {
            String whole = document.getBlocks().stream()
                    .map(com.zhixing.core.parser.BlockTextRenderer::render)
                    .reduce("", (a, b) -> a + "\n" + b)
                    .strip();
            return assembler.assemble(List.of(ChunkDraft.builder().content(whole)
                    .metadata(context.metadata(0)).build()), context);
        }
        return assembler.assemble(dispatcher.dispatch(document, context), context);
    }

    /**
     * 预算缺省便捷入口。
     */
    public List<ChunkDraft> chunk(ParsedDocument document, ChunkContext context) {
        return chunk(document,
                ChunkContext.builder()
                        .budget(ChunkBudget.orDefault(context.getBudget()))
                        .kbId(context.getKbId())
                        .docId(context.getDocId())
                        .docName(context.getDocName())
                        .collectionName(context.getCollectionName())
                        .headingPath(context.getHeadingPath())
                        .build(),
                ParseProfile.STANDARD);
    }
}
