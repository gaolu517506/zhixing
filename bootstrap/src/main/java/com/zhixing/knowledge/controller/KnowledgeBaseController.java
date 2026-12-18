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

package com.zhixing.knowledge.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.knowledge.controller.request.KnowledgeBaseCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeBaseUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeBaseVO;
import com.zhixing.knowledge.service.KnowledgeBaseService;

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
 * 知识库端点（endpoints.md §5.1）。
 */
@Validated
@RestController
@RequestMapping("/knowledge-base")
@RequiredArgsConstructor
public class KnowledgeBaseController {

    private final KnowledgeBaseService knowledgeBaseService;

    @PostMapping
    public Result<String> create(@RequestBody KnowledgeBaseCreateRequest request) {
        return Results.success(knowledgeBaseService.create(request, "admin"));
    }

    @PutMapping("/{kb-id}")
    public Result<Void> update(@PathVariable("kb-id") String kbId,
                               @RequestBody KnowledgeBaseUpdateRequest request) {
        knowledgeBaseService.update(kbId, request, "admin");
        return Results.success(null);
    }

    @DeleteMapping("/{kb-id}")
    public Result<Void> delete(@PathVariable("kb-id") String kbId) {
        knowledgeBaseService.delete(kbId);
        return Results.success(null);
    }

    @GetMapping("/{kb-id}")
    public Result<KnowledgeBaseVO> getById(@PathVariable("kb-id") String kbId) {
        return Results.success(knowledgeBaseService.getById(kbId));
    }

    @GetMapping
    public Result<IPage<KnowledgeBaseVO>> page(
            @RequestParam(value = "current", defaultValue = "1") int current,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "name", required = false) String name) {
        return Results.success(knowledgeBaseService.page(current, size, name));
    }
}
