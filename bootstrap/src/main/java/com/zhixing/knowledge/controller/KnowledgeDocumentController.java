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

import org.springframework.web.multipart.MultipartFile;

import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;
import com.zhixing.knowledge.service.KnowledgeDocumentService;

import lombok.RequiredArgsConstructor;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;

/**
 * 知识库文档管理端点（本票落地端到端链路必需的 #2 上传与 #5 查询；
 * 其余分页/启停/预览端点随窗口 4 后续票补齐）。
 */
@Validated
@RestController
@RequestMapping("/knowledge-base")
@RequiredArgsConstructor
public class KnowledgeDocumentController {

    private final KnowledgeDocumentService documentService;

    /**
     * 上传文档（multipart：part file + form 字段），事务消息异步分块。
     */
    @PostMapping("/{kb-id}/docs/upload")
    public Result<KnowledgeDocumentVO> upload(@PathVariable("kb-id") String kbId,
                                              @RequestPart(value = "file", required = false) MultipartFile file,
                                              KnowledgeDocumentUploadRequest request) {
        return Results.success(documentService.upload(kbId, request, file, "admin"));
    }

    /**
     * 按 ID 查询文档（状态轮询入口）。
     */
    @GetMapping("/docs/{docId}")
    public Result<KnowledgeDocumentVO> getById(@PathVariable("docId") String docId) {
        return Results.success(documentService.getById(docId));
    }
}
