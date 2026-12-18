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

import com.zhixing.core.chunk.model.ChunkBudget;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分块上下文：预算 + 文档定位 + 章节路径（HeadingHandler 状态机维护，随块推进更新）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkContext {

    /** 分块预算 */
    private ChunkBudget budget;

    /** 知识库 ID */
    private String kbId;

    /** 文档 ID */
    private String docId;

    /** 文档名 */
    private String docName;

    /** Collection 名称 */
    private String collectionName;

    /** 当前章节路径（如 「安装指南 / 环境要求」） */
    private String headingPath;

    /**
     * 基于当前上下文派生元数据（chunkIndex 由 Assembler 统一编号）。
     */
    public com.zhixing.core.chunk.model.ChunkMetadata metadata(Integer chunkIndex) {
        return com.zhixing.core.chunk.model.ChunkMetadata.builder()
                .kbId(kbId)
                .docId(docId)
                .docName(docName)
                .collectionName(collectionName)
                .chunkIndex(chunkIndex)
                .headingPath(headingPath)
                .build();
    }
}
