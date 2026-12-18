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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.ingestion.controller.request.IngestionPipelineCreateRequest;
import com.zhixing.ingestion.controller.request.IngestionPipelineUpdateRequest;
import com.zhixing.ingestion.controller.vo.IngestionPipelineVO;

/**
 * 摄取流水线管理服务契约。
 */
public interface IngestionPipelineService {

    /**
     * 创建流水线（含节点链表）。
     */
    IngestionPipelineVO create(IngestionPipelineCreateRequest request, String operatorId);

    /**
     * 更新流水线（nodes 全量替换）。
     */
    IngestionPipelineVO update(String id, IngestionPipelineUpdateRequest request, String operatorId);

    /**
     * 按 ID 查询（含节点）。
     */
    IngestionPipelineVO getById(String id);

    /**
     * 分页查询（keyword 匹配名称）。
     */
    IPage<IngestionPipelineVO> page(int pageNo, int pageSize, String keyword);

    /**
     * 逻辑删除流水线。
     */
    void delete(String id);
}
