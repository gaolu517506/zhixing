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

package com.zhixing.ingestion.service.impl;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.framework.context.UserContext;
import com.zhixing.ingestion.service.IntentTreeService;
import com.zhixing.rag.controller.request.IntentNodeBatchRequest;
import com.zhixing.rag.controller.request.IntentNodeCreateRequest;
import com.zhixing.rag.controller.request.IntentNodeUpdateRequest;
import com.zhixing.rag.controller.vo.IntentNodeTreeVO;
import com.zhixing.rag.dao.entity.IntentNodeDO;
import com.zhixing.rag.dao.mapper.IntentNodeMapper;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

/**
 * 意图树管理实现：按 parentCode 构建递归树，CRUD 与批量启停/删除（逻辑删）。
 */
@Service
@RequiredArgsConstructor
public class IntentTreeServiceImpl implements IntentTreeService {

    private final IntentNodeMapper intentNodeMapper;

    @Override
    public List<IntentNodeTreeVO> trees() {
        List<IntentNodeDO> all = intentNodeMapper.selectList(Wrappers.<IntentNodeDO>lambdaQuery()
                .orderByAsc(IntentNodeDO::getSortOrder).orderByAsc(IntentNodeDO::getId));
        Map<String, IntentNodeTreeVO> byCode = new LinkedHashMap<>();
        for (IntentNodeDO node : all) {
            byCode.put(node.getIntentCode(), toVo(node));
        }
        List<IntentNodeTreeVO> roots = new ArrayList<>();
        for (IntentNodeDO node : all) {
            IntentNodeTreeVO vo = byCode.get(node.getIntentCode());
            String parent = node.getParentCode();
            if (parent == null || parent.isBlank() || !byCode.containsKey(parent)) {
                roots.add(vo);
            } else {
                byCode.get(parent).getChildren().add(vo);
            }
        }
        return roots;
    }

    @Override
    public String create(IntentNodeCreateRequest request) {
        if (request.getName() == null || request.getName().isBlank()) {
            throw new IllegalArgumentException("节点名称必填");
        }
        IntentNodeDO entity = IntentNodeDO.builder()
                .kbId(request.getKbId())
                .collectionNames(request.getCollectionNames())
                .intentCode(request.getIntentCode())
                .name(request.getName())
                .level(request.getLevel() == null ? 0 : request.getLevel())
                .parentCode(request.getParentCode())
                .description(request.getDescription())
                .examples(request.getExamples() == null ? null : JSONUtil.toJsonStr(request.getExamples()))
                .mcpToolId(request.getMcpToolId())
                .topK(request.getTopK())
                .kind(request.getKind() == null ? 0 : request.getKind())
                .sortOrder(request.getSortOrder() == null ? 0 : request.getSortOrder())
                .enabled(request.getEnabled() == null ? 1 : request.getEnabled())
                .promptSnippet(request.getPromptSnippet())
                .promptTemplate(request.getPromptTemplate())
                .paramPromptTemplate(request.getParamPromptTemplate())
                .createBy(UserContext.getUsername())
                .updateBy(UserContext.getUsername())
                .build();
        intentNodeMapper.insert(entity);
        return entity.getId();
    }

    @Override
    public void update(String id, IntentNodeUpdateRequest request) {
        IntentNodeDO entity = intentNodeMapper.selectById(id);
        if (entity == null) {
            throw new IllegalArgumentException("意图节点不存在: " + id);
        }
        if (request.getName() != null) entity.setName(request.getName());
        if (request.getLevel() != null) entity.setLevel(request.getLevel());
        if (request.getParentCode() != null) entity.setParentCode(request.getParentCode());
        if (request.getDescription() != null) entity.setDescription(request.getDescription());
        if (request.getExamples() != null) entity.setExamples(JSONUtil.toJsonStr(request.getExamples()));
        if (request.getCollectionName() != null) entity.setCollectionName(request.getCollectionName());
        if (request.getCollectionNames() != null) entity.setCollectionNames(request.getCollectionNames());
        if (request.getTopK() != null) entity.setTopK(request.getTopK());
        if (request.getKind() != null) entity.setKind(request.getKind());
        if (request.getSortOrder() != null) entity.setSortOrder(request.getSortOrder());
        if (request.getEnabled() != null) entity.setEnabled(request.getEnabled());
        if (request.getPromptSnippet() != null) entity.setPromptSnippet(request.getPromptSnippet());
        if (request.getPromptTemplate() != null) entity.setPromptTemplate(request.getPromptTemplate());
        if (request.getParamPromptTemplate() != null) entity.setParamPromptTemplate(request.getParamPromptTemplate());
        entity.setUpdateBy(UserContext.getUsername());
        intentNodeMapper.updateById(entity);
    }

    @Override
    public void delete(String id) {
        intentNodeMapper.deleteById(id);
    }

    @Override
    public void batchEnable(IntentNodeBatchRequest request, boolean enabled) {
        if (request == null || request.getIds() == null || request.getIds().isEmpty()) {
            return;
        }
        for (String id : request.getIds()) {
            IntentNodeDO entity = intentNodeMapper.selectById(id);
            if (entity != null) {
                entity.setEnabled(enabled ? 1 : 0);
                intentNodeMapper.updateById(entity);
            }
        }
    }

    @Override
    public void batchDelete(IntentNodeBatchRequest request) {
        if (request == null || request.getIds() == null || request.getIds().isEmpty()) {
            return;
        }
        for (String id : request.getIds()) {
            intentNodeMapper.deleteById(id);
        }
    }

    private IntentNodeTreeVO toVo(IntentNodeDO node) {
        return IntentNodeTreeVO.builder()
                .id(node.getId())
                .intentCode(node.getIntentCode())
                .name(node.getName())
                .level(node.getLevel())
                .parentCode(node.getParentCode())
                .description(node.getDescription())
                .examples(node.getExamples())
                .collectionName(node.getCollectionName())
                .collectionNames(node.getCollectionNames())
                .topK(node.getTopK())
                .kind(node.getKind())
                .sortOrder(node.getSortOrder())
                .enabled(node.getEnabled())
                .mcpToolId(node.getMcpToolId())
                .promptSnippet(node.getPromptSnippet())
                .promptTemplate(node.getPromptTemplate())
                .paramPromptTemplate(node.getParamPromptTemplate())
                .build();
    }
}
