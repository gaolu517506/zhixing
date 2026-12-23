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

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.context.UserContext;
import com.zhixing.rag.controller.request.QueryTermMappingCreateRequest;
import com.zhixing.rag.controller.request.QueryTermMappingPageRequest;
import com.zhixing.rag.controller.request.QueryTermMappingUpdateRequest;
import com.zhixing.rag.controller.vo.QueryTermMappingVO;
import com.zhixing.rag.dao.entity.QueryTermMappingDO;
import com.zhixing.rag.dao.mapper.QueryTermMappingMapper;
import com.zhixing.rag.service.QueryTermMappingAdminService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/**
 * 词映射管理实现（endpoints.md §7）：分页/详情/创建/更新/逻辑删除。
 */
@Service
@RequiredArgsConstructor
public class QueryTermMappingAdminServiceImpl implements QueryTermMappingAdminService {

    private final QueryTermMappingMapper mappingMapper;

    @Override
    public IPage<QueryTermMappingVO> page(QueryTermMappingPageRequest request) {
        Page<QueryTermMappingDO> page = mappingMapper.selectPage(
                new Page<>(request.getCurrent(), request.getSize()),
                Wrappers.<QueryTermMappingDO>lambdaQuery()
                        .and(request.getKeyword() != null && !request.getKeyword().isBlank(), wrapper -> wrapper
                                .like(QueryTermMappingDO::getSourceTerm, request.getKeyword())
                                .or().like(QueryTermMappingDO::getTargetTerm, request.getKeyword()))
                        .orderByDesc(QueryTermMappingDO::getPriority));
        return page.convert(this::toVo);
    }

    @Override
    public QueryTermMappingVO getById(String id) {
        QueryTermMappingDO entity = mappingMapper.selectById(id);
        return entity == null ? null : toVo(entity);
    }

    @Override
    public String create(QueryTermMappingCreateRequest request) {
        if (request.getSourceTerm() == null || request.getSourceTerm().isBlank()
                || request.getTargetTerm() == null || request.getTargetTerm().isBlank()) {
            throw new IllegalArgumentException("sourceTerm 与 targetTerm 必填");
        }
        QueryTermMappingDO entity = QueryTermMappingDO.builder()
                .sourceTerm(request.getSourceTerm())
                .targetTerm(request.getTargetTerm())
                .matchType(request.getMatchType() == null ? 1 : request.getMatchType())
                .priority(request.getPriority() == null ? 100 : request.getPriority())
                .enabled(request.getEnabled() == null || request.getEnabled() ? 1 : 0)
                .remark(request.getRemark())
                .createBy(UserContext.getUsername())
                .updateBy(UserContext.getUsername())
                .build();
        mappingMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void update(String id, QueryTermMappingUpdateRequest request) {
        QueryTermMappingDO entity = mappingMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("词映射不存在: " + id);
        }
        if (request.getSourceTerm() != null) entity.setSourceTerm(request.getSourceTerm());
        if (request.getTargetTerm() != null) entity.setTargetTerm(request.getTargetTerm());
        if (request.getMatchType() != null) entity.setMatchType(request.getMatchType());
        if (request.getPriority() != null) entity.setPriority(request.getPriority());
        if (request.getEnabled() != null) entity.setEnabled(request.getEnabled() ? 1 : 0);
        if (request.getRemark() != null) entity.setRemark(request.getRemark());
        entity.setUpdateBy(UserContext.getUsername());
        mappingMapper.updateById(entity);
    }

    @Override
    public void delete(String id) {
        mappingMapper.deleteById(id);
    }

    private QueryTermMappingVO toVo(QueryTermMappingDO entity) {
        return QueryTermMappingVO.builder()
                .id(entity.getId())
                .sourceTerm(entity.getSourceTerm())
                .targetTerm(entity.getTargetTerm())
                .matchType(entity.getMatchType())
                .priority(entity.getPriority())
                .enabled(entity.getEnabled() != null && entity.getEnabled() == 1)
                .remark(entity.getRemark())
                .createTime(entity.getCreateTime())
                .updateTime(entity.getUpdateTime())
                .build();
    }
}
