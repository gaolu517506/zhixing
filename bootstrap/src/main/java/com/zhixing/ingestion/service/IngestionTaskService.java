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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.ingestion.controller.request.IngestionTaskCreateRequest;
import com.zhixing.ingestion.controller.vo.IngestionTaskNodeVO;
import com.zhixing.ingestion.controller.vo.IngestionTaskVO;
import com.zhixing.ingestion.domain.result.IngestionResult;

import org.springframework.web.multipart.MultipartFile;

/**
 * 采集任务服务契约：创建并同步执行、上传并同步执行、任务与节点查询。
 */
public interface IngestionTaskService {

    /**
     * 创建并同步执行任务。
     */
    IngestionResult create(IngestionTaskCreateRequest request, String operatorId);

    /**
     * 上传文件并同步执行任务（multipart part file）。
     */
    IngestionResult upload(String pipelineId, MultipartFile file, String operatorId);

    /**
     * 查询任务详情（含节点日志）。
     */
    IngestionTaskVO getTask(String id);

    /**
     * 查询任务节点执行记录（按 node_order 升序）。
     */
    List<IngestionTaskNodeVO> listNodes(String taskId);

    /**
     * 分页查询任务（status 可空过滤）。
     */
    IPage<IngestionTaskVO> page(int pageNo, int pageSize, String status);
}
