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

package com.zhixing.knowledge.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.knowledge.controller.request.KnowledgeChunkBatchRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkPageRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeChunkVO;

/**
 * 分块管理服务契约（endpoints.md §5.3：更新后重嵌入、启停、批量启停）；
 * 操作人由服务层从登录上下文取（UserContext）。
 */
public interface KnowledgeChunkService {

    IPage<KnowledgeChunkVO> page(String docId, KnowledgeChunkPageRequest request);

    KnowledgeChunkVO create(String docId, KnowledgeChunkCreateRequest request);

    void update(String docId, String chunkId, KnowledgeChunkUpdateRequest request);

    void delete(String docId, String chunkId);

    void enable(String docId, String chunkId, boolean value);

    void batchEnable(String docId, boolean value, KnowledgeChunkBatchRequest request);
}
