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

package com.zhixing.core.chunk.model;

import java.util.List;

import com.zhixing.core.chunk.blockaware.ChunkContext;

import org.springframework.stereotype.Component;

/**
 * 分块装配器：对分块器产出统一编号（chunkIndex 文档内从 0 起连续）并回填元数据。
 */
@Component
public class ChunkAssembler {

    /**
     * 编号并回填元数据（chunkIndex 统一连续编号；headingPath 保留分块时的路径快照，
     * 不受后续标题推进影响）。
     */
    public List<ChunkDraft> assemble(List<ChunkDraft> drafts, ChunkContext context) {
        for (int i = 0; i < drafts.size(); i++) {
            ChunkDraft draft = drafts.get(i);
            String headingPath = draft.getMetadata() == null ? null : draft.getMetadata().getHeadingPath();
            com.zhixing.core.chunk.model.ChunkMetadata rebuilt = context.metadata(i);
            rebuilt.setHeadingPath(headingPath);
            draft.setMetadata(rebuilt);
        }
        return drafts;
    }

    /**
     * 从草稿定稿 Chunk（id 由雪花生成）。
     */
    public List<Chunk> toChunks(List<String> ids, List<ChunkDraft> drafts) {
        if (ids.size() != drafts.size()) {
            throw new IllegalStateException("分块定稿失败: id 数量与草稿数量不一致");
        }
        return java.util.stream.IntStream.range(0, ids.size())
                .mapToObj(i -> Chunk.fromDraft(ids.get(i), drafts.get(i)))
                .toList();
    }
}
