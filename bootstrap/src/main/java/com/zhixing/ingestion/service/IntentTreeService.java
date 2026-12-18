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

package com.zhixing.ingestion.service;

import java.util.List;

import com.zhixing.rag.controller.request.IntentNodeBatchRequest;
import com.zhixing.rag.controller.request.IntentNodeCreateRequest;
import com.zhixing.rag.controller.request.IntentNodeUpdateRequest;
import com.zhixing.rag.controller.vo.IntentNodeTreeVO;

/**
 * 意图树管理服务契约（endpoints.md §6）。
 */
public interface IntentTreeService {

    List<IntentNodeTreeVO> trees();

    String create(IntentNodeCreateRequest request, String operatorId);

    void update(String id, IntentNodeUpdateRequest request, String operatorId);

    void delete(String id);

    void batchEnable(IntentNodeBatchRequest request, boolean enabled);

    void batchDelete(IntentNodeBatchRequest request);
}
