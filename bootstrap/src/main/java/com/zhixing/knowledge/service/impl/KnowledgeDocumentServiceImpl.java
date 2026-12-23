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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.context.UserContext;
import com.zhixing.framework.distributedid.CustomIdentifierGenerator;
import com.zhixing.framework.mq.producer.MessageQueueProducer;
import com.zhixing.ingestion.dao.entity.IngestionPipelineDO;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineMapper;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentPageRequest;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUpdateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeDocumentUploadRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentChunkLogVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentSearchVO;
import com.zhixing.knowledge.controller.vo.KnowledgeDocumentVO;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeChunkDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentChunkLogDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentChunkLogMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.enums.DocumentStatus;
import com.zhixing.knowledge.enums.SourceType;
import com.zhixing.knowledge.mq.event.KnowledgeDocumentChunkEvent;
import com.zhixing.knowledge.service.KnowledgeDocumentScheduleService;
import com.zhixing.knowledge.service.KnowledgeDocumentService;
import com.zhixing.rag.config.RagStorageProperties;
import com.zhixing.rag.core.storage.ObjectStorageClient;
import com.zhixing.rag.core.vector.VectorStoreService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * 知识库文档服务实现：上传先落对象存储 kb-bucket（key = collectionName/docId/fileName），
 * 事务消息仅携带对象引用 fileKey（消费端经 ObjectStorageClient 读字节）；
 * preview/file 从对象存储读；删除联动清理对象与向量；chunkLogs 回填 pipelineName。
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
    private final CustomIdentifierGenerator identifierGenerator;
    private final KnowledgeDocumentChunkLogMapper chunkLogMapper;
    private final KnowledgeChunkMapper chunkMapper;
    private final VectorStoreService vectorStoreService;
    private final ObjectStorageClient objectStorageClient;
    private final RagStorageProperties storageProperties;
    private final IngestionPipelineMapper pipelineMapper;
    private final KnowledgeDocumentScheduleService scheduleService;

    @Override
    public KnowledgeDocumentVO upload(String kbId, KnowledgeDocumentUploadRequest request, MultipartFile file) {
        KnowledgeBaseDO knowledgeBase = baseMapper.selectById(kbId);
        if (knowledgeBase == null) {
            throw new IllegalArgumentException("知识库不存在: " + kbId);
        }
        try {
            byte[] content = file == null ? new byte[0] : file.getBytes();
            String fileName = file == null ? request.getSourceLocation() : file.getOriginalFilename();
            if (fileName == null || fileName.isBlank()) {
                fileName = "upload.bin";
            }
            String extension = fileName.contains(".")
                    ? fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase() : "txt";
            String fileType = "md".equals(extension) || "markdown".equals(extension) ? "md" : extension;

            KnowledgeDocumentDO document = KnowledgeDocumentDO.builder()
                    .kbId(kbId)
                    .docName(fileName)
                    .enabled(1)
                    .chunkCount(0)
                    .fileType(fileType)
                    .fileSize((long) content.length)
                    .processMode(request.getProcessMode() == null ? "chunk" : request.getProcessMode())
                    .status(DocumentStatus.PENDING.name().toLowerCase())
                    .sourceType(request.getSourceType() == null
                            ? SourceType.FILE.name().toLowerCase() : request.getSourceType())
                    .sourceLocation(request.getSourceLocation())
                    .scheduleEnabled(Boolean.TRUE.equals(request.getScheduleEnabled()) ? 1 : 0)
                    .scheduleCron(request.getScheduleCron())
                    .ingestionSpec(request.getIngestionSpec())
                    .pipelineId(request.getPipelineId())
                    .createdBy(UserContext.getUsername())
                    .updatedBy(UserContext.getUsername())
                    .build();
            document.setId(identifierGenerator.nextUUID(document));
            String fileKey = knowledgeBase.getCollectionName() + "/" + document.getId() + "/" + fileName;
            objectStorageClient.putObject(storageProperties.getKbBucket(), fileKey, content,
                    file.getContentType());
            document.setFileUrl(fileKey);

            KnowledgeDocumentChunkEvent event = KnowledgeDocumentChunkEvent.builder()
                    .docId(document.getId())
                    .kbId(kbId)
                    .collectionName(knowledgeBase.getCollectionName())
                    .docName(document.getDocName())
                    .fileType(fileType)
                    .fileKey(fileKey)
                    .ingestionSpec(request.getIngestionSpec())
                    .operatorId(UserContext.getUsername())
                    .build();

            AtomicReference<String> docIdRef = new AtomicReference<>();
            messageQueueProducer.sendInTransaction(CHUNK_TOPIC, document.getId(), "文档上传分块", event,
                    tx -> {
                        documentMapper.insert(document);
                        docIdRef.set(document.getId());
                        log.info("本地事务提交：文档行已插入 docId={} status=PENDING fileKey={}",
                                document.getId(), fileKey);
                    });
            document.setId(docIdRef.get());
            return toVo(document);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("文档上传失败: " + ex.getMessage(), ex);
        }
    }

    @Override
    public void triggerChunk(String docId) {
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
                .fileKey(document.getFileUrl())
                .ingestionSpec(document.getIngestionSpec())
                .operatorId(UserContext.getUsername())
                .build();
        document.setStatus(DocumentStatus.PENDING.name().toLowerCase());
        documentMapper.updateById(document);
        scheduleService.upsertSchedule(documentMapper.selectById(docId));
        messageQueueProducer.send(CHUNK_TOPIC, docId, "文档重分块", event);
    }

    @Override
    public KnowledgeDocumentVO getById(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        return document == null ? null : toVo(document);
    }

    @Override
    public void markRunning(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document != null) {
            document.setStatus(DocumentStatus.RUNNING.name().toLowerCase());
            documentMapper.updateById(document);
            log.info("状态流转：docId={} → RUNNING", docId);
        }
    }

    @Override
    public void markSuccess(String docId, int chunkCount) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document != null) {
            document.setStatus(DocumentStatus.SUCCESS.name().toLowerCase());
            document.setChunkCount(chunkCount);
            documentMapper.updateById(document);
            log.info("状态流转：docId={} → SUCCESS chunkCount={}", docId, chunkCount);
        }
    }

    @Override
    public void markFailed(String docId, String errorMessage) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document != null) {
            document.setStatus(DocumentStatus.FAILED.name().toLowerCase());
            documentMapper.updateById(document);
            log.info("状态流转：docId={} → FAILED 原因: {}", docId, errorMessage);
        }
    }

    @Override
    public void delete(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            return;
        }
        documentMapper.deleteById(docId);
        chunkMapper.delete(Wrappers.<KnowledgeChunkDO>lambdaQuery().eq(KnowledgeChunkDO::getDocId, docId));
        scheduleService.deleteByDocId(docId);
        KnowledgeBaseDO base = baseMapper.selectById(document.getKbId());
        if (base != null && base.getCollectionName() != null) {
            vectorStoreService.deleteByDocument(com.zhixing.core.chunk.model.ChunkMetadata.builder()
                    .docId(docId).collectionName(base.getCollectionName()).build());
        }
        if (document.getFileUrl() != null && !document.getFileUrl().isBlank()) {
            try {
                objectStorageClient.deleteObject(storageProperties.getKbBucket(), document.getFileUrl());
            } catch (Exception ex) {
                log.warn("删除文档对象存储清理失败: {}", ex.getMessage());
            }
        }
    }

    @Override
    public void update(String docId, KnowledgeDocumentUpdateRequest request) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            throw new IllegalArgumentException("文档不存在: " + docId);
        }
        if (request.getDocName() != null) {
            document.setDocName(request.getDocName());
        }
        if (request.getProcessMode() != null) {
            document.setProcessMode(request.getProcessMode());
        }
        if (request.getIngestionSpec() != null) {
            document.setIngestionSpec(request.getIngestionSpec());
        }
        if (request.getPipelineId() != null) {
            document.setPipelineId(request.getPipelineId());
        }
        if (request.getSourceLocation() != null) {
            document.setSourceLocation(request.getSourceLocation());
        }
        if (request.getScheduleEnabled() != null) {
            document.setScheduleEnabled(request.getScheduleEnabled());
        }
        if (request.getScheduleCron() != null) {
            document.setScheduleCron(request.getScheduleCron());
        }
        document.setUpdatedBy(UserContext.getUsername());
        documentMapper.updateById(document);
        scheduleService.upsertSchedule(documentMapper.selectById(docId));
    }

    @Override
    public IPage<KnowledgeDocumentVO> page(String kbId, KnowledgeDocumentPageRequest request) {
        Page<KnowledgeDocumentDO> page = documentMapper.selectPage(
                new Page<>(request.getCurrent(), request.getSize()),
                Wrappers.<KnowledgeDocumentDO>lambdaQuery()
                        .eq(KnowledgeDocumentDO::getKbId, kbId)
                        .eq(request.getStatus() != null && !request.getStatus().isBlank(),
                                KnowledgeDocumentDO::getStatus, request.getStatus())
                        .like(request.getKeyword() != null && !request.getKeyword().isBlank(),
                                KnowledgeDocumentDO::getDocName, request.getKeyword())
                        .orderByDesc(KnowledgeDocumentDO::getCreateTime));
        return page.convert(this::toVo);
    }

    @Override
    public List<KnowledgeDocumentSearchVO> search(String keyword, int limit) {
        Page<KnowledgeDocumentDO> page = documentMapper.selectPage(new Page<>(1, Math.max(1, limit)),
                Wrappers.<KnowledgeDocumentDO>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), KnowledgeDocumentDO::getDocName, keyword)
                        .orderByDesc(KnowledgeDocumentDO::getCreateTime));
        List<KnowledgeDocumentSearchVO> result = new ArrayList<>();
        for (KnowledgeDocumentDO document : page.getRecords()) {
            KnowledgeBaseDO base = baseMapper.selectById(document.getKbId());
            result.add(KnowledgeDocumentSearchVO.builder()
                    .id(document.getId())
                    .kbId(document.getKbId())
                    .docName(document.getDocName())
                    .kbName(base == null ? null : base.getName())
                    .build());
        }
        return result;
    }

    @Override
    public void enable(String docId, boolean value) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            throw new IllegalArgumentException("文档不存在: " + docId);
        }
        document.setEnabled(value ? 1 : 0);
        document.setUpdatedBy(UserContext.getUsername());
        documentMapper.updateById(document);
        scheduleService.syncScheduleIfExists(documentMapper.selectById(docId));
    }

    @Override
    public IPage<KnowledgeDocumentChunkLogVO> chunkLogs(String docId, int current, int size) {
        Page<KnowledgeDocumentChunkLogDO> page = chunkLogMapper.selectPage(new Page<>(current, size),
                Wrappers.<KnowledgeDocumentChunkLogDO>lambdaQuery()
                        .eq(KnowledgeDocumentChunkLogDO::getDocId, docId)
                        .orderByDesc(KnowledgeDocumentChunkLogDO::getCreateTime));
        return page.convert(log -> {
            String pipelineName = null;
            if (log.getPipelineId() != null && !log.getPipelineId().isBlank()) {
                IngestionPipelineDO pipeline = pipelineMapper.selectById(log.getPipelineId());
                pipelineName = pipeline == null ? null : pipeline.getName();
            }
            return KnowledgeDocumentChunkLogVO.builder()
                    .id(log.getId())
                    .docId(log.getDocId())
                    .status(log.getStatus())
                    .processMode(log.getProcessMode())
                    .parseProfile(log.getParseProfile())
                    .pipelineId(log.getPipelineId())
                    .pipelineName(pipelineName)
                    .extractDuration(log.getExtractDuration())
                    .chunkDuration(log.getChunkDuration())
                    .embedDuration(log.getEmbedDuration())
                    .persistDuration(log.getPersistDuration())
                    .totalDuration(log.getTotalDuration())
                    .chunkCount(log.getChunkCount())
                    .errorMessage(log.getErrorMessage())
                    .startTime(log.getStartTime())
                    .endTime(log.getEndTime())
                    .createTime(log.getCreateTime())
                    .build();
        });
    }

    @Override
    public String preview(String docId) {
        return new String(fileContent(docId), StandardCharsets.UTF_8);
    }

    @Override
    public byte[] fileContent(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            throw new IllegalArgumentException("文档不存在: " + docId);
        }
        if (document.getFileUrl() == null || document.getFileUrl().isBlank()) {
            return new byte[0];
        }
        return objectStorageClient.getObject(storageProperties.getKbBucket(), document.getFileUrl());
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
