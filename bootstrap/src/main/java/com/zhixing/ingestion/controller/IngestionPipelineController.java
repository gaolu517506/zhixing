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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.ingestion.controller.request.IngestionPipelineCreateRequest;
import com.zhixing.ingestion.controller.request.IngestionPipelineUpdateRequest;
import com.zhixing.ingestion.controller.vo.IngestionPipelineVO;
import com.zhixing.ingestion.service.IngestionPipelineService;

import lombok.RequiredArgsConstructor;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 摄取流水线端点（endpoints.md §10.1）。
 */
@Validated
@RestController
@RequestMapping("/ingestion/pipelines")
@RequiredArgsConstructor
public class IngestionPipelineController {

    private final IngestionPipelineService pipelineService;

    @PostMapping
    public Result<IngestionPipelineVO> create(@RequestBody IngestionPipelineCreateRequest request) {
        return Results.success(pipelineService.create(request, "admin"));
    }

    @PutMapping("/{id}")
    public Result<IngestionPipelineVO> update(@PathVariable("id") String id,
                                              @RequestBody IngestionPipelineUpdateRequest request) {
        return Results.success(pipelineService.update(id, request, "admin"));
    }

    @GetMapping("/{id}")
    public Result<IngestionPipelineVO> getById(@PathVariable("id") String id) {
        return Results.success(pipelineService.getById(id));
    }

    @GetMapping
    public Result<IPage<IngestionPipelineVO>> page(
            @RequestParam(value = "pageNo", defaultValue = "1") int pageNo,
            @RequestParam(value = "pageSize", defaultValue = "10") int pageSize,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Results.success(pipelineService.page(pageNo, pageSize, keyword));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        pipelineService.delete(id);
        return Results.success(null);
    }
}
