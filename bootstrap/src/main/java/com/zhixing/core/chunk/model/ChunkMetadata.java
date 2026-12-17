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

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分块元数据：随分块落库并向量 metadata 注入（doc_id/chunk_index 强制键），
 * 新增字段自动出现在所有索引后端。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkMetadata {

    /** 知识库 ID */
    private String kbId;

    /** 文档 ID */
    private String docId;

    /** 文档名 */
    private String docName;

    /** Collection 名称 */
    private String collectionName;

    /** 分块序号（文档内从 0 起） */
    private Integer chunkIndex;

    /** 章节路径（标题层级拼接） */
    private String headingPath;

    /**
     * 转向量存储 metadata（LinkedHashMap 保序；doc_id/chunk_index 强制写入）。
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("doc_id", docId);
        map.put("chunk_index", chunkIndex);
        if (kbId != null) {
            map.put("kb_id", kbId);
        }
        if (docName != null) {
            map.put("doc_name", docName);
        }
        if (collectionName != null) {
            map.put("collection_name", collectionName);
        }
        if (headingPath != null && !headingPath.isBlank()) {
            map.put("heading_path", headingPath);
        }
        return map;
    }
}
