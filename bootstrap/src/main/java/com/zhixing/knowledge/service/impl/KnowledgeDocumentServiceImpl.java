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

package com.zhixing.knowledge.service.impl;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.framework.mq.producer.MessageQueueProducer;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.enums.DocumentStatus;
import com.zhixing.knowledge.enums.SourceType;
import com.zhixing.knowledge.mq.event.KnowledgeDocumentChunkEvent;
import com.zhixing.knowledge.service.KnowledgeDocumentService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库文档服务实现：上传走 RocketMQ 事务消息（半消息 → 本地事务插文档行 →
 * commit），分块异步化；状态流转由消费端回调本服务完成。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KnowledgeDocumentServiceImpl implements KnowledgeDocumentService {

    /** 知识文档分块事务消息 topic（chunk 模式） */
    public static final String CHUNK_TOPIC = "zhixing-knowledge-doc-chunk-topic";

    private final KnowledgeDocumentMapper documentMapper;
    private final KnowledgeBaseMapper baseMapper;
    private final MessageQueueProducer messageQueueProducer;
    private final TransactionTemplate transactionTemplate;
    private final com.zhixing.framework.distributedid.CustomIdentifierGenerator identifierGenerator;

    @Override
    public KnowledgeDocumentVO upload(String kbId, KnowledgeDocumentUploadRequest request, MultipartFile file,
                                      String operatorId) {
        KnowledgeBaseDO knowledgeBase = baseMapper.selectById(kbId);
        if (knowledgeBase == null) {
            throw new IllegalArgumentException("知识库不存在: " + kbId);
        }
        try {
            byte[] content = file == null ? new byte[0] : file.getBytes();
            String fileName = file == null ? request.getSourceLocation() : file.getOriginalFilename();
            String extension = fileName != null && fileName.contains(".")
                    ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase() : "txt";
            String fileType = "md".equals(extension) || "markdown".equals(extension) ? "md" : extension;

            KnowledgeDocumentDO document = KnowledgeDocumentDO.builder()
                    .kbId(kbId)
                    .docName(fileName)
                    .enabled(1)
                    .chunkCount(0)
                    .fileUrl("/local/" + kbId + "/" + fileName)
                    .fileType(fileType)
                    .processMode(request.getProcessMode() == null ? "chunk" : request.getProcessMode())
                    .status(DocumentStatus.PENDING.name().toLowerCase())
                    .sourceType(request.getSourceType() == null
                            ? SourceType.FILE.name().toLowerCase() : request.getSourceType())
                    .sourceLocation(request.getSourceLocation())
                    .scheduleEnabled(Boolean.TRUE.equals(request.getScheduleEnabled()) ? 1 : 0)
                    .scheduleCron(request.getScheduleCron())
                    .ingestionSpec(request.getIngestionSpec())
                    .pipelineId(request.getPipelineId())
                    .createdBy(operatorId)
                    .updatedBy(operatorId)
                    .build();
            // 发送前显式定稿雪花 id：事务消息 keys/body 依赖它，insert 时 MP 见非空 id 不再覆盖
            document.setId(identifierGenerator.nextUUID(document));

            KnowledgeDocumentChunkEvent event = KnowledgeDocumentChunkEvent.builder()
                    .docId(document.getId())
                    .kbId(kbId)
                    .collectionName(knowledgeBase.getCollectionName())
                    .docName(document.getDocName())
                    .fileType(fileType)
                    .fileBytes(Base64.getEncoder().encodeToString(content))
                    .ingestionSpec(request.getIngestionSpec())
                    .operatorId(operatorId)
                    .build();

            // 事务消息：本地事务 = 插入文档行；提交后分块事件对消费者可见
            // （body 直接传事件载荷，framework Adapter 内部统一包 MessageWrapper）
            AtomicReference<String> docIdRef = new AtomicReference<>();
            messageQueueProducer.sendInTransaction(CHUNK_TOPIC, document.getId(),
                    "文档上传分块",
                    event,
                    tx -> {
                        documentMapper.insert(document);
                        docIdRef.set(document.getId());
                        log.info("本地事务提交：文档行已插入 docId={} status=PENDING", document.getId());
                    });
            document.setId(docIdRef.get());
            return toVo(document);
        } catch (Exception ex) {
            throw new IllegalStateException("文档上传失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void triggerChunk(String docId, String operatorId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            throw new IllegalArgumentException("文档不存在: " + docId);
        }
        KnowledgeBaseDO knowledgeBase = baseMapper.selectById(document.getKbId());
        KnowledgeDocumentChunkEvent event = KnowledgeDocumentChunkEvent.builder()
                .docId(docId)
                .kbId(document.getKbId())
                .collectionName(knowledgeBase == null ? "default" : knowledgeBase.getCollectionName())
                .docName(document.getDocName())
                .fileType(document.getFileType())
                .ingestionSpec(document.getIngestionSpec())
                .operatorId(operatorId)
                .build();
        documentMapper.update(null, Wrappers.<KnowledgeDocumentDO>lambdaUpdate()
                .eq(KnowledgeDocumentDO::getId, docId)
                .set(KnowledgeDocumentDO::getStatus, DocumentStatus.PENDING.name().toLowerCase()));
        messageQueueProducer.send(CHUNK_TOPIC, docId, "文档重分块", event);
    }

    @Override
    public KnowledgeDocumentVO getById(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        return document == null ? null : toVo(document);
    }

    @Override
    public void markRunning(String docId) {
        documentMapper.update(null, Wrappers.<KnowledgeDocumentDO>lambdaUpdate()
                .eq(KnowledgeDocumentDO::getId, docId)
                .set(KnowledgeDocumentDO::getStatus, DocumentStatus.RUNNING.name().toLowerCase()));
        log.info("状态流转：docId={} → RUNNING", docId);
    }

    @Override
    public void markSuccess(String docId, int chunkCount) {
        documentMapper.update(null, Wrappers.<KnowledgeDocumentDO>lambdaUpdate()
                .eq(KnowledgeDocumentDO::getId, docId)
                .set(KnowledgeDocumentDO::getStatus, DocumentStatus.SUCCESS.name().toLowerCase())
                .set(KnowledgeDocumentDO::getChunkCount, chunkCount));
        log.info("状态流转：docId={} → SUCCESS chunkCount={}", docId, chunkCount);
    }

    @Override
    public void markFailed(String docId, String errorMessage) {
        documentMapper.update(null, Wrappers.<KnowledgeDocumentDO>lambdaUpdate()
                .eq(KnowledgeDocumentDO::getId, docId)
                .set(KnowledgeDocumentDO::getStatus, DocumentStatus.FAILED.name().toLowerCase()));
        log.info("状态流转：docId={} → FAILED 原因: {}", docId, errorMessage);
    }

    private KnowledgeDocumentVO toVo(KnowledgeDocumentDO document) {
        return KnowledgeDocumentVO.builder()
                .id(document.getId())
                .kbId(document.getKbId())
                .docName(document.getDocName())
                .sourceType(document.getSourceType())
                .sourceLocation(document.getSourceLocation())
                .scheduleEnabled(document.getScheduleEnabled())
                .scheduleCron(document.getScheduleCron())
                .enabled(document.getEnabled() != null && document.getEnabled() == 1)
                .chunkCount(document.getChunkCount())
                .fileUrl(document.getFileUrl())
                .fileType(document.getFileType())
                .fileSize(document.getFileSize())
                .processMode(document.getProcessMode())
                .ingestionSpec(document.getIngestionSpec())
                .pipelineId(document.getPipelineId())
                .status(document.getStatus())
                .createdBy(document.getCreatedBy())
                .updatedBy(document.getUpdatedBy())
                .createTime(toLocalDateTime(document.getCreateTime()))
                .updateTime(toLocalDateTime(document.getUpdateTime()))
                .chunksEdited(false)
                .build();
    }

    private java.time.LocalDateTime toLocalDateTime(java.util.Date date) {
        return date == null ? null
                : date.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime();
    }
}
