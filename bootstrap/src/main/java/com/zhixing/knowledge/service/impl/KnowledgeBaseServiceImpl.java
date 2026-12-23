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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.context.UserContext;
import com.zhixing.knowledge.controller.request.KnowledgeBaseCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeBasePageRequest;
import com.zhixing.knowledge.controller.request.KnowledgeBaseUpdateRequest;
import com.zhixing.knowledge.controller.vo.KnowledgeBaseVO;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeChunkDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.service.KnowledgeBaseService;
import com.zhixing.rag.config.RagStorageProperties;
import com.zhixing.rag.core.storage.ObjectStorageClient;
import com.zhixing.rag.core.vector.VectorStoreAdmin;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/**
 * 知识库管理实现：CRUD + documentCount 统计；删除时联动清理文档/分块行与向量集合。
 */
@Service
@RequiredArgsConstructor
public class KnowledgeBaseServiceImpl implements KnowledgeBaseService {

    private final KnowledgeBaseMapper baseMapper;
    private final KnowledgeDocumentMapper documentMapper;
    private final KnowledgeChunkMapper chunkMapper;
    private final VectorStoreAdmin vectorStoreAdmin;
    private final ObjectStorageClient objectStorageClient;
    private final RagStorageProperties storageProperties;

    @Override
    public String create(KnowledgeBaseCreateRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("知识库名称必填");
        }
        KnowledgeBaseDO entity = KnowledgeBaseDO.builder()
                .name(request.getName())
                .embeddingModel(request.getEmbeddingModel())
                .collectionName(request.getCollectionName())
                .createdBy(UserContext.getUsername())
                .updatedBy(UserContext.getUsername())
                .build();
        baseMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void update(String kbId, KnowledgeBaseUpdateRequest request) {
        KnowledgeBaseDO entity = baseMapper.selectById(kbId);
        if (entity == null) {
            throw new IllegalArgumentException("知识库不存在: " + kbId);
        }
        if (request.getName() != null) {
            entity.setName(request.getName());
        }
        if (request.getEmbeddingModel() != null) {
            entity.setEmbeddingModel(request.getEmbeddingModel());
        }
        entity.setUpdatedBy(UserContext.getUsername());
        baseMapper.updateById(entity);
    }

    @Override
    public void delete(String kbId) {
        KnowledgeBaseDO entity = baseMapper.selectById(kbId);
        if (entity == null) {
            return;
        }
        baseMapper.deleteById(kbId);
        documentMapper.delete(Wrappers.<KnowledgeDocumentDO>lambdaQuery()
                .eq(KnowledgeDocumentDO::getKbId, kbId));
        chunkMapper.delete(Wrappers.<KnowledgeChunkDO>lambdaQuery()
                .eq(KnowledgeChunkDO::getKbId, kbId));
        if (entity.getCollectionName() != null && !entity.getCollectionName().isBlank()) {
            vectorStoreAdmin.dropVectorSpace(entity.getCollectionName());
            try {
                objectStorageClient.deleteByPrefix(storageProperties.getKbBucket(),
                        entity.getCollectionName() + "/");
            } catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger(KnowledgeBaseServiceImpl.class)
                        .warn("知识库对象存储 prefix 清理失败: {}", ex.getMessage());
            }
        }
    }

    @Override
    public KnowledgeBaseVO getById(String kbId) {
        KnowledgeBaseDO entity = baseMapper.selectById(kbId);
        return entity == null ? null : toVo(entity);
    }

    @Override
    public IPage<KnowledgeBaseVO> page(KnowledgeBasePageRequest request) {
        Page<KnowledgeBaseDO> page = baseMapper.selectPage(new Page<>(request.getCurrent(), request.getSize()),
                Wrappers.<KnowledgeBaseDO>lambdaQuery()
                        .like(request.getName() != null && !request.getName().isBlank(),
                                KnowledgeBaseDO::getName, request.getName())
                        .orderByDesc(KnowledgeBaseDO::getCreateTime));
        return page.convert(this::toVo);
    }

    private KnowledgeBaseVO toVo(KnowledgeBaseDO entity) {
        Long documentCount = documentMapper.selectCount(Wrappers.<KnowledgeDocumentDO>lambdaQuery()
                .eq(KnowledgeDocumentDO::getKbId, entity.getId()));
        return KnowledgeBaseVO.builder()
                .id(entity.getId())
                .name(entity.getName())
                .embeddingModel(entity.getEmbeddingModel())
                .collectionName(entity.getCollectionName())
                .documentCount(documentCount)
                .createdBy(entity.getCreatedBy())
                .createTime(entity.getCreateTime())
                .updateTime(entity.getUpdateTime())
                .build();
    }
}
