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
import com.zhixing.knowledge.controller.request.KnowledgeChunkBatchRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeChunkVO;
import com.zhixing.knowledge.service.KnowledgeChunkService;

import lombok.RequiredArgsConstructor;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chunk 管理端点（endpoints.md §5.3）。
 */
@Validated
@RestController
@RequestMapping("/knowledge-base/docs/{doc-id}/chunks")
@RequiredArgsConstructor
public class KnowledgeChunkController {

    private final KnowledgeChunkService chunkService;

    @GetMapping
    public Result<IPage<KnowledgeChunkVO>> page(@PathVariable("doc-id") String docId,
                                                @RequestParam(value = "current", defaultValue = "1") int current,
                                                @RequestParam(value = "size", defaultValue = "10") int size,
                                                @RequestParam(value = "enabled", required = false) Integer enabled) {
        return Results.success(chunkService.page(docId, current, size, enabled));
    }

    @PostMapping
    public Result<KnowledgeChunkVO> create(@PathVariable("doc-id") String docId,
                                           @RequestBody KnowledgeChunkCreateRequest request) {
        return Results.success(chunkService.create(docId, request, "admin"));
    }

    @PutMapping("/{chunk-id}")
    public Result<Void> update(@PathVariable("doc-id") String docId,
                               @PathVariable("chunk-id") String chunkId,
                               @RequestBody KnowledgeChunkUpdateRequest request) {
        chunkService.update(docId, chunkId, request, "admin");
        return Results.success(null);
    }

    @DeleteMapping("/{chunk-id}")
    public Result<Void> delete(@PathVariable("doc-id") String docId,
                               @PathVariable("chunk-id") String chunkId) {
        chunkService.delete(docId, chunkId);
        return Results.success(null);
    }

    @PatchMapping("/{chunk-id}/enable")
    public Result<Void> enable(@PathVariable("doc-id") String docId,
                               @PathVariable("chunk-id") String chunkId,
                               @RequestParam("value") boolean value) {
        chunkService.enable(docId, chunkId, value, "admin");
        return Results.success(null);
    }

    @PatchMapping("/batch-enable")
    public Result<Void> batchEnable(@PathVariable("doc-id") String docId,
                                    @RequestParam("value") boolean value,
                                    @RequestBody(required = false) KnowledgeChunkBatchRequest request) {
        chunkService.batchEnable(docId, value, request, "admin");
        return Results.success(null);
    }
}
