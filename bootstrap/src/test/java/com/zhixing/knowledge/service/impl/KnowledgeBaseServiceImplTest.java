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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.knowledge.controller.request.KnowledgeBaseCreateRequest;
import com.zhixing.knowledge.controller.request.KnowledgeBaseUpdateRequest;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.rag.config.RagStorageProperties;
import com.zhixing.rag.core.storage.ObjectStorageClient;
import com.zhixing.rag.core.vector.VectorStoreAdmin;

/**
 * 知识库服务操作人来源测试：创建人/更新人取登录上下文用户名（不再由 Controller 传入）。
 */
class KnowledgeBaseServiceImplTest {

    private final KnowledgeBaseMapper baseMapper = org.mockito.Mockito.mock(KnowledgeBaseMapper.class);
    private final KnowledgeDocumentMapper documentMapper = org.mockito.Mockito.mock(KnowledgeDocumentMapper.class);
    private final KnowledgeChunkMapper chunkMapper = org.mockito.Mockito.mock(KnowledgeChunkMapper.class);
    private final VectorStoreAdmin vectorStoreAdmin = org.mockito.Mockito.mock(VectorStoreAdmin.class);
    private final ObjectStorageClient objectStorageClient = org.mockito.Mockito.mock(ObjectStorageClient.class);
    private final RagStorageProperties storageProperties = new RagStorageProperties();

    private KnowledgeBaseServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeBaseServiceImpl(baseMapper, documentMapper, chunkMapper,
                vectorStoreAdmin, objectStorageClient, storageProperties);
        UserContext.set(LoginUser.builder().userId("1001").username("alice").role("user").build());
    }

    @AfterEach
    void cleanContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("创建知识库：createdBy/updatedBy 取登录上下文用户名")
    void createRecordsLoginUserAsCreator() {
        when(baseMapper.insert(any(KnowledgeBaseDO.class))).thenAnswer(invocation -> {
            KnowledgeBaseDO entity = invocation.getArgument(0);
            entity.setId("kb-1");
            return 1;
        });
        KnowledgeBaseCreateRequest request = new KnowledgeBaseCreateRequest();
        request.setName("测试库");

        service.create(request);

        ArgumentCaptor<KnowledgeBaseDO> captor = ArgumentCaptor.forClass(KnowledgeBaseDO.class);
        verify(baseMapper).insert(captor.capture());
        assertThat(captor.getValue().getCreatedBy()).isEqualTo("alice");
        assertThat(captor.getValue().getUpdatedBy()).isEqualTo("alice");
    }

    @Test
    @DisplayName("更新知识库：updatedBy 取登录上下文用户名（管理员改名记录管理员）")
    void updateRecordsLoginUserAsUpdater() {
        KnowledgeBaseDO existing = KnowledgeBaseDO.builder()
                .id("kb-1").name("旧名").embeddingModel("m").collectionName("c").build();
        when(baseMapper.selectById("kb-1")).thenReturn(existing);
        KnowledgeBaseUpdateRequest request = new KnowledgeBaseUpdateRequest();
        request.setName("新名");

        service.update("kb-1", request);

        ArgumentCaptor<KnowledgeBaseDO> captor = ArgumentCaptor.forClass(KnowledgeBaseDO.class);
        verify(baseMapper).updateById(captor.capture());
        assertThat(captor.getValue().getUpdatedBy()).isEqualTo("alice");
        assertThat(captor.getValue().getName()).isEqualTo("新名");
    }
}
