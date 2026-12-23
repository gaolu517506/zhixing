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

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.core.ingest.embed.ChunkEmbeddingService;
import com.zhixing.framework.context.UserContext;
import com.zhixing.knowledge.controller.request.KnowledgeChunkBatchRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkPageRequest;
import com.zhixing.knowledge.controller.request.KnowledgeChunkUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeChunkVO;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeChunkDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.service.KnowledgeChunkService;
import com.zhixing.rag.core.vector.VectorStoreService;

import cn.hutool.crypto.digest.DigestUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/**
 * 分块管理实现：关系行与向量双写（创建/更新后重嵌入并 upsert，删除清向量，启停更新 enabled）。
 */
@Service
@RequiredArgsConstructor
public class KnowledgeChunkServiceImpl implements KnowledgeChunkService {

    private final KnowledgeChunkMapper chunkMapper;
    private final KnowledgeDocumentMapper documentMapper;
    private final KnowledgeBaseMapper baseMapper;
    private final ChunkEmbeddingService chunkEmbeddingService;
    private final VectorStoreService vectorStoreService;

    @Override
    public IPage<KnowledgeChunkVO> page(String docId, KnowledgeChunkPageRequest request) {
        Page<KnowledgeChunkDO> page = chunkMapper.selectPage(new Page<>(request.getCurrent(), request.getSize()),
                Wrappers.<KnowledgeChunkDO>lambdaQuery()
                        .eq(KnowledgeChunkDO::getDocId, docId)
                        .eq(request.getEnabled() != null, KnowledgeChunkDO::getEnabled, request.getEnabled())
                        .orderByAsc(KnowledgeChunkDO::getChunkIndex));
        return page.convert(this::toVo);
    }

    @Override
    public KnowledgeChunkVO create(String docId, KnowledgeChunkCreateRequest request) {
        KnowledgeDocumentDO document = requireDocument(docId);
        String content = request.getContent() == null ? "" : request.getContent();
        KnowledgeChunkDO entity = KnowledgeChunkDO.builder()
                .kbId(document.getKbId())
                .docId(docId)
                .chunkIndex(request.getIndex() == null ? 0 : request.getIndex())
                .content(content)
                .contentHash(DigestUtil.sha256Hex(content))
                .charCount(content.length())
                .tokenCount(tokenCount(content))
                .embeddingText(content)
                .enabled(1)
                .createdBy(UserContext.getUsername())
                .build();
        if (request.getChunkId() != null && !request.getChunkId().isBlank()) {
            entity.setId(request.getChunkId());
        }
        chunkMapper.insert(entity);
        embedAndUpsert(document, entity);
        return toVo(entity);
    }

    @Override
    public void update(String docId, String chunkId, KnowledgeChunkUpdateRequest request) {
        KnowledgeChunkDO entity = requireChunk(docId, chunkId);
        if (request.getContent() != null) {
            entity.setContent(request.getContent());
            entity.setContentHash(DigestUtil.sha256Hex(request.getContent()));
            entity.setCharCount(request.getContent().length());
            entity.setTokenCount(tokenCount(request.getContent()));
            entity.setEmbeddingText(request.getContent());
        }
        entity.setUpdatedBy(UserContext.getUsername());
        chunkMapper.updateById(entity);
        embedAndUpsert(requireDocument(docId), entity);
    }

    @Override
    public void delete(String docId, String chunkId) {
        requireChunk(docId, chunkId);
        chunkMapper.deleteById(chunkId);
        vectorStoreService.deleteByIds(List.of(chunkId));
    }

    @Override
    public void enable(String docId, String chunkId, boolean value) {
        KnowledgeChunkDO entity = requireChunk(docId, chunkId);
        entity.setEnabled(value ? 1 : 0);
        entity.setUpdatedBy(UserContext.getUsername());
        chunkMapper.updateById(entity);
    }

    @Override
    public void batchEnable(String docId, boolean value, KnowledgeChunkBatchRequest request) {
        List<String> chunkIds = request == null || request.getChunkIds() == null || request.getChunkIds().isEmpty()
                ? null : request.getChunkIds();
        for (KnowledgeChunkDO chunk : chunkMapper.selectList(Wrappers.<KnowledgeChunkDO>lambdaQuery()
                .eq(KnowledgeChunkDO::getDocId, docId)
                .in(chunkIds != null, KnowledgeChunkDO::getId, chunkIds))) {
            chunk.setEnabled(value ? 1 : 0);
            chunk.setUpdatedBy(UserContext.getUsername());
            chunkMapper.updateById(chunk);
        }
    }

    private void embedAndUpsert(KnowledgeDocumentDO document, KnowledgeChunkDO chunk) {
        KnowledgeBaseDO base = baseMapper.selectById(document.getKbId());
        if (base == null || base.getCollectionName() == null || base.getCollectionName().isBlank()) {
            return;
        }
        ChunkMetadata metadata = ChunkMetadata.builder()
                .kbId(document.getKbId())
                .docId(document.getId())
                .docName(document.getDocName())
                .collectionName(base.getCollectionName())
                .chunkIndex(chunk.getChunkIndex() == null ? 0 : chunk.getChunkIndex())
                .build();
        ChunkDraft draft = ChunkDraft.builder()
                .content(chunk.getContent())
                .metadata(metadata)
                .build();
        EmbeddedChunk embedded = chunkEmbeddingService.embed(List.of(draft), base.getCollectionName()).get(0);
        vectorStoreService.upsert(Chunk.fromDraft(chunk.getId(), draft), embedded);
    }

    private KnowledgeDocumentDO requireDocument(String docId) {
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        if (document == null) {
            throw new IllegalArgumentException("文档不存在: " + docId);
        }
        return document;
    }

    private KnowledgeChunkDO requireChunk(String docId, String chunkId) {
        KnowledgeChunkDO chunk = chunkMapper.selectById(chunkId);
        if (chunk == null || !docId.equals(chunk.getDocId())) {
            throw new IllegalArgumentException("分块不存在: " + chunkId);
        }
        return chunk;
    }

    private int tokenCount(String content) {
        if (content == null || content.isBlank()) {
            return 0;
        }
        return content.split("\\s+").length;
    }

    private KnowledgeChunkVO toVo(KnowledgeChunkDO entity) {
        return KnowledgeChunkVO.builder()
                .id(entity.getId())
                .kbId(entity.getKbId())
                .docId(entity.getDocId())
                .chunkIndex(entity.getChunkIndex())
                .content(entity.getContent())
                .contentHash(entity.getContentHash())
                .charCount(entity.getCharCount())
                .tokenCount(entity.getTokenCount())
                .enabled(entity.getEnabled())
                .createTime(toLocalDateTime(entity.getCreateTime()))
                .updateTime(toLocalDateTime(entity.getUpdateTime()))
                .build();
    }

    private LocalDateTime toLocalDateTime(java.util.Date date) {
        return date == null ? null : date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();
    }
}
