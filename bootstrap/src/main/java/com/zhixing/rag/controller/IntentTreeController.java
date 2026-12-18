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

package com.zhixing.rag.controller;

import java.util.List;

import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.ingestion.service.IntentTreeService;
import com.zhixing.rag.controller.request.IntentNodeBatchRequest;
import com.zhixing.rag.controller.request.IntentNodeCreateRequest;
import com.zhixing.rag.controller.request.IntentNodeUpdateRequest;
import com.zhixing.rag.controller.vo.IntentNodeTreeVO;

import lombok.RequiredArgsConstructor;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 意图树端点（endpoints.md §6：4 个写端点返回 void 无 Result 包装）。
 */
@Validated
@RestController
@RequestMapping("/intent-tree")
@RequiredArgsConstructor
public class IntentTreeController {

    private final IntentTreeService intentTreeService;

    @GetMapping("/trees")
    public Result<List<IntentNodeTreeVO>> trees() {
        return Results.success(intentTreeService.trees());
    }

    @PostMapping
    public Result<String> create(@RequestBody IntentNodeCreateRequest request) {
        return Results.success(intentTreeService.create(request, "admin"));
    }

    @PutMapping("/{id}")
    public void update(@PathVariable("id") String id, @RequestBody IntentNodeUpdateRequest request) {
        intentTreeService.update(id, request, "admin");
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable("id") String id) {
        intentTreeService.delete(id);
    }

    @PostMapping("/batch/enable")
    public void batchEnable(@RequestBody IntentNodeBatchRequest request) {
        intentTreeService.batchEnable(request, true);
    }

    @PostMapping("/batch/disable")
    public void batchDisable(@RequestBody IntentNodeBatchRequest request) {
        intentTreeService.batchEnable(request, false);
    }

    @PostMapping("/batch/delete")
    public void batchDelete(@RequestBody IntentNodeBatchRequest request) {
        intentTreeService.batchDelete(request);
    }
}
