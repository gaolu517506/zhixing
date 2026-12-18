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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUpdateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.IngestionSpecSchemaVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentChunkLogVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentSearchVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;
import com.zhixing.knowledge.service.KnowledgeDocumentService;
import com.zhixing.knowledge.support.IngestionSpecSchemaProvider;

import jakarta.servlet.http.HttpServletResponse;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库文档管理端点（endpoints.md §5.2 全 12 端点）。
 */
@Validated
@RestController
@RequestMapping("/knowledge-base")
@RequiredArgsConstructor
public class KnowledgeDocumentController {

    private static final Map<String, String> FILE_TYPE_CONTENT_TYPE = Map.ofEntries(
            Map.entry("pdf", "application/pdf"),
            Map.entry("markdown", "text/markdown"),
            Map.entry("md", "text/markdown"),
            Map.entry("txt", "text/plain"),
            Map.entry("csv", "text/csv;charset=utf-8"),
            Map.entry("xls", "application/vnd.ms-excel"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("png", "image/png"),
            Map.entry("jpg", "image/jpeg"),
            Map.entry("jpeg", "image/jpeg"),
            Map.entry("svg", "image/svg+xml"));

    private final KnowledgeDocumentService documentService;
    private final IngestionSpecSchemaProvider schemaProvider;

    @GetMapping("/docs/ingestion-spec-schema")
    public Result<IngestionSpecSchemaVO> ingestionSpecSchema() {
        return Results.success(schemaProvider.schema());
    }

    @PostMapping("/{kb-id}/docs/upload")
    public Result<KnowledgeDocumentVO> upload(@PathVariable("kb-id") String kbId,
                                              @RequestPart(value = "file", required = false) MultipartFile file,
                                              KnowledgeDocumentUploadRequest request) {
        return Results.success(documentService.upload(kbId, request, file, "admin"));
    }

    @PostMapping("/docs/{doc-id}/chunk")
    public Result<Void> chunk(@PathVariable("doc-id") String docId) {
        documentService.triggerChunk(docId, "admin");
        return Results.success(null);
    }

    @DeleteMapping("/docs/{doc-id}")
    public Result<Void> delete(@PathVariable("doc-id") String docId) {
        documentService.delete(docId);
        return Results.success(null);
    }

    @GetMapping("/docs/{docId}")
    public Result<KnowledgeDocumentVO> getById(@PathVariable("docId") String docId) {
        return Results.success(documentService.getById(docId));
    }

    @PutMapping("/docs/{docId}")
    public Result<Void> update(@PathVariable("docId") String docId,
                               @RequestBody KnowledgeDocumentUpdateRequest request) {
        documentService.update(docId, request, "admin");
        return Results.success(null);
    }

    @GetMapping("/{kb-id}/docs")
    public Result<IPage<KnowledgeDocumentVO>> page(
            @PathVariable("kb-id") String kbId,
            @RequestParam(value = "current", defaultValue = "1") int current,
            @RequestParam(value = "size", defaultValue = "10") int size,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "keyword", required = false) String keyword) {
        return Results.success(documentService.page(kbId, current, size, status, keyword));
    }

    @GetMapping("/docs/search")
    public Result<List<KnowledgeDocumentSearchVO>> search(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "limit", defaultValue = "8") int limit) {
        return Results.success(documentService.search(keyword, limit));
    }

    @PatchMapping("/docs/{docId}/enable")
    public Result<Void> enable(@PathVariable("docId") String docId, @RequestParam("value") boolean value) {
        documentService.enable(docId, value, "admin");
        return Results.success(null);
    }

    @GetMapping("/docs/{docId}/chunk-logs")
    public Result<IPage<KnowledgeDocumentChunkLogVO>> chunkLogs(
            @PathVariable("docId") String docId,
            @RequestParam(value = "current", defaultValue = "1") int current,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        return Results.success(documentService.chunkLogs(docId, current, size));
    }

    @GetMapping("/docs/{docId}/preview")
    public Result<String> preview(@PathVariable("docId") String docId) {
        return Results.success(documentService.preview(docId));
    }

    @GetMapping("/docs/{docId}/file")
    public void file(@PathVariable("docId") String docId, HttpServletResponse response) throws Exception {
        KnowledgeDocumentVO document = documentService.getById(docId);
        if (document == null) {
            response.setStatus(404);
            return;
        }
        byte[] bytes = documentService.fileContent(docId);
        String fileType = document.getFileType() == null ? "" : document.getFileType().toLowerCase();
        response.setContentType(FILE_TYPE_CONTENT_TYPE.getOrDefault(fileType, "application/octet-stream"));
        String encodedName = URLEncoder.encode(document.getDocName() == null ? "file" : document.getDocName(),
                StandardCharsets.UTF_8).replace("+", "%20");
        response.setHeader("Content-Disposition", "inline; filename=\"" + encodedName + "\"");
        response.setContentLength(bytes.length);
        response.getOutputStream().write(bytes);
        response.flushBuffer();
    }
}
