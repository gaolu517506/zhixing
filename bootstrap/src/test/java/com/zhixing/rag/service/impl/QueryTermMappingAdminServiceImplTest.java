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

package com.zhixing.rag.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.rag.controller.request.QueryTermMappingCreateRequest;
import com.zhixing.rag.controller.request.QueryTermMappingUpdateRequest;
import com.zhixing.rag.dao.entity.QueryTermMappingDO;
import com.zhixing.rag.dao.mapper.QueryTermMappingMapper;

/**
 * 词映射服务操作人来源测试：createBy/updateBy 取登录上下文用户名。
 */
class QueryTermMappingAdminServiceImplTest {

    private final QueryTermMappingMapper mappingMapper = mock(QueryTermMappingMapper.class);

    private QueryTermMappingAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new QueryTermMappingAdminServiceImpl(mappingMapper);
        UserContext.set(LoginUser.builder().userId("1001").username("alice").role("user").build());
    }

    @AfterEach
    void cleanContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("创建词映射：createBy/updateBy 取登录上下文用户名")
    void createRecordsLoginUserAsCreator() {
        QueryTermMappingCreateRequest request = new QueryTermMappingCreateRequest();
        request.setSourceTerm("原始词");
        request.setTargetTerm("目标词");

        service.create(request);

        ArgumentCaptor<QueryTermMappingDO> captor = ArgumentCaptor.forClass(QueryTermMappingDO.class);
        verify(mappingMapper).insert(captor.capture());
        assertThat(captor.getValue().getCreateBy()).isEqualTo("alice");
        assertThat(captor.getValue().getUpdateBy()).isEqualTo("alice");
    }

    @Test
    @DisplayName("更新词映射：updateBy 取登录上下文用户名")
    void updateRecordsLoginUserAsUpdater() {
        QueryTermMappingDO existing = QueryTermMappingDO.builder()
                .id("1").sourceTerm("旧").targetTerm("旧").matchType(1).priority(100).enabled(1).build();
        when(mappingMapper.selectById("1")).thenReturn(existing);
        QueryTermMappingUpdateRequest request = new QueryTermMappingUpdateRequest();
        request.setTargetTerm("新目标词");

        service.update("1", request);

        ArgumentCaptor<QueryTermMappingDO> captor = ArgumentCaptor.forClass(QueryTermMappingDO.class);
        verify(mappingMapper).updateById(captor.capture());
        assertThat(captor.getValue().getUpdateBy()).isEqualTo("alice");
    }
}
