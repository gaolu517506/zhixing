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

package com.zhixing.ingestion.controller;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.ingestion.controller.request.IngestionTaskCreateRequest;
import com.zhixing.ingestion.controller.vo.IngestionTaskNodeVO;
import com.zhixing.ingestion.controller.vo.IngestionTaskVO;
import com.zhixing.ingestion.domain.result.IngestionResult;
import com.zhixing.ingestion.service.IngestionTaskService;

import lombok.RequiredArgsConstructor;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 采集任务端点（endpoints.md §10.2）。
 */
@Validated
@RestController
@RequestMapping("/ingestion/tasks")
@RequiredArgsConstructor
public class IngestionTaskController {

    private final IngestionTaskService taskService;

    @PostMapping
    public Result<IngestionResult> create(@RequestBody IngestionTaskCreateRequest request) {
        return Results.success(taskService.create(request, "admin"));
    }

    @PostMapping("/upload")
    public Result<IngestionResult> upload(@RequestParam("pipelineId") String pipelineId,
                                          @RequestParam("file") MultipartFile file) {
        return Results.success(taskService.upload(pipelineId, file, "admin"));
    }

    @GetMapping("/{id}")
    public Result<IngestionTaskVO> getTask(@PathVariable("id") String id) {
        return Results.success(taskService.getTask(id));
    }

    @GetMapping("/{id}/nodes")
    public Result<List<IngestionTaskNodeVO>> listNodes(@PathVariable("id") String id) {
        return Results.success(taskService.listNodes(id));
    }

    @GetMapping
    public Result<IPage<IngestionTaskVO>> page(
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize,
            @RequestParam(value = "status", required = false) String status) {
        return Results.success(taskService.page(pageNo, pageSize, status));
    }
}
