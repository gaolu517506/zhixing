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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.rag.controller.request.QueryTermMappingCreateRequest;
import com.zhixing.rag.controller.request.QueryTermMappingUpdateRequest;
import com.zhixing.rag.controller.vo.QueryTermMappingVO;
import com.zhixing.rag.service.QueryTermMappingAdminService;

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
 * 词映射端点（endpoints.md §7）。
 */
@Validated
@RestController
@RequestMapping("/mappings")
@RequiredArgsConstructor
public class QueryTermMappingController {

    private final QueryTermMappingAdminService mappingService;

    @GetMapping
    public Result<IPage<QueryTermMappingVO>> page(
            @RequestParam(value = "current", defaultValue = "1") int current,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Results.success(mappingService.page(current, size, keyword));
    }

    @GetMapping("/{id}")
    public Result<QueryTermMappingVO> getById(@PathVariable("id") String id) {
        return Results.success(mappingService.getById(id));
    }

    @PostMapping
    public Result<String> create(@RequestBody QueryTermMappingCreateRequest request) {
        return Results.success(mappingService.create(request, "admin"));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable("id") String id,
                               @RequestBody QueryTermMappingUpdateRequest request) {
        mappingService.update(id, request, "admin");
        return Results.success(null);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") String id) {
        mappingService.delete(id);
        return Results.success(null);
    }
}
