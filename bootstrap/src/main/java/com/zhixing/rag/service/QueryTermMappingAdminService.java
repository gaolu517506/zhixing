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

package com.zhixing.rag.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.rag.controller.request.QueryTermMappingCreateRequest;
import com.zhixing.rag.controller.request.QueryTermMappingPageRequest;
import com.zhixing.rag.controller.request.QueryTermMappingUpdateRequest;
import com.zhixing.rag.controller.vo.QueryTermMappingVO;

/**
 * 词映射管理服务契约（endpoints.md §7）：操作人由服务层从登录上下文取（UserContext）。
 */
public interface QueryTermMappingAdminService {

    IPage<QueryTermMappingVO> page(QueryTermMappingPageRequest request);

    QueryTermMappingVO getById(String id);

    String create(QueryTermMappingCreateRequest request);

    void update(String id, QueryTermMappingUpdateRequest request);

    void delete(String id);
}
