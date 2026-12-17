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

/**
 * 块感知分块器契约：处理特定类型的 Block 产出零到多个草稿；
 * 实现按 supports 声明可处理的块类型，由 Dispatcher 分发。
 */
public interface BlockChunker {

    /**
     * 是否支持该块类型。
     */
    boolean supports(Block.BlockType type);

    /**
     * 分块：块内容在预算内整块产出，超预算按块类型语义切分（代码/HTML 表格不切）。
     */
    List<ChunkDraft> chunk(Block block, ChunkContext context);
}
