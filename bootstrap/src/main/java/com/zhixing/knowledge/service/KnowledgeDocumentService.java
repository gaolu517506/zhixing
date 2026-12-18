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

package com.zhixing.knowledge.service;

import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUpdateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentChunkLogVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentSearchVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;

import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库文档服务契约：上传、状态流转、查询、更新、删除、启停、分块日志、预览/下载。
 */
public interface KnowledgeDocumentService {

    KnowledgeDocumentVO upload(String kbId, KnowledgeDocumentUploadRequest request, MultipartFile file,
                               String operatorId);

    void triggerChunk(String docId, String operatorId);

    KnowledgeDocumentVO getById(String docId);

    void markRunning(String docId);

    void markSuccess(String docId, int chunkCount);

    void markFailed(String docId, String errorMessage);

    void delete(String docId);

    void update(String docId, KnowledgeDocumentUpdateRequest request, String operatorId);

    IPage<KnowledgeDocumentVO> page(String kbId, int current, int size, String status, String keyword);

    List<KnowledgeDocumentSearchVO> search(String keyword, int limit);

    void enable(String docId, boolean value, String operatorId);

    IPage<KnowledgeDocumentChunkLogVO> chunkLogs(String docId, int current, int size);

    String preview(String docId);

    byte[] fileContent(String docId);
}
