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

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 最终分块：落库态（id 由雪花生成后与草稿内容 + 元数据定稿）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Chunk {

    /** 分块 ID（雪花） */
    private String id;

    /** 分块内容 */
    private String content;

    /** 元数据 */
    private ChunkMetadata metadata;

    /**
     * 从草稿定稿（id 外部赋予）。
     */
    public static Chunk fromDraft(String id, ChunkDraft draft) {
        return new Chunk(id, draft.getContent(), draft.getMetadata());
    }
}
