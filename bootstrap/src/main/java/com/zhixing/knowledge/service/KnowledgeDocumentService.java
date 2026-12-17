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

import org.springframework.web.multipart.MultipartFile;

import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;

/**
 * 知识库文档服务契约：上传（事务消息异步分块）、状态流转与查询。
 */
public interface KnowledgeDocumentService {

    /**
     * 上传文档：本地事务插入文档行（PENDING）→ 事务消息投递分块事件。
     *
     * @return 文档 VO（含状态 PENDING）
     */
    KnowledgeDocumentVO upload(String kbId, KnowledgeDocumentUploadRequest request, MultipartFile file,
                               String operatorId);

    /**
     * 触发重分块（状态回 RUNNING 重新投递分块事件）。
     */
    void triggerChunk(String docId, String operatorId);

    /**
     * 按 ID 查询文档 VO；不存在返回 null。
     */
    KnowledgeDocumentVO getById(String docId);

    /**
     * 状态流转：RUNNING（分块开始）。
     */
    void markRunning(String docId);

    /**
     * 状态流转：SUCCESS（分块完成，回填分块数量）。
     */
    void markSuccess(String docId, int chunkCount);

    /**
     * 状态流转：FAILED。
     */
    void markFailed(String docId, String errorMessage);
}
