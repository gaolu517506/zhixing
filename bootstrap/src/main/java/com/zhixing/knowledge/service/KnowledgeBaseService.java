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
import com.zhixing.knowledge.controller.request.KnowledgeBaseCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeBaseUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeBaseVO;

/**
 * 知识库管理服务契约（endpoints.md §5.1）。
 */
public interface KnowledgeBaseService {

    String create(KnowledgeBaseCreateRequest request, String operatorId);

    void update(String kbId, KnowledgeBaseUpdateRequest request, String operatorId);

    void delete(String kbId);

    KnowledgeBaseVO getById(String kbId);

    IPage<KnowledgeBaseVO> page(int current, int size, String name);
}
