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

package com.zhixing.core.ingest.sink;

import java.util.List;

import com.zhixing.core.chunk.model.Chunk;

/**
 * 分块落库契约：把定稿分块写入关系表（t_knowledge_chunk）。
 */
public interface ChunkSink {

    /**
     * 落库分块（先清旧后写新由调用方编排）。
     *
     * @return 落库条数
     */
    int write(List<Chunk> chunks);
}
