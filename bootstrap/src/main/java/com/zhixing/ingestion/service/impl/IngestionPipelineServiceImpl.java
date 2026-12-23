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
import java.util.List;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.context.UserContext;
import com.zhixing.ingestion.controller.request.IngestionPipelineCreateRequest;
import com.zhixing.ingestion.controller.request.IngestionPipelineNodeRequest;
import com.zhixing.ingestion.controller.request.IngestionPipelineUpdateRequest;
import com.zhixing.ingestion.controller.vo.IngestionPipelineNodeVO;
import com.zhixing.ingestion.controller.vo.IngestionPipelineVO;
import com.zhixing.ingestion.dao.entity.IngestionPipelineDO;
import com.zhixing.ingestion.dao.entity.IngestionPipelineNodeDO;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineMapper;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineNodeMapper;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.pipeline.PipelineDefinition;
import com.zhixing.ingestion.service.IngestionPipelineService;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 摄取流水线管理实现：创建/更新先做链路校验（PipelineDefinition.resolveExecutionOrder），
 * 更新时旧节点物理删除后重建（避免 (pipeline_id,node_id,deleted) 唯一键冲突）。
 */
@Service
@RequiredArgsConstructor
public class IngestionPipelineServiceImpl implements IngestionPipelineService {

    private final IngestionPipelineMapper pipelineMapper;
    private final IngestionPipelineNodeMapper pipelineNodeMapper;
    private final org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public IngestionPipelineVO create(IngestionPipelineCreateRequest request) {
        validateNodes(request.getNodes());
        IngestionPipelineDO pipeline = IngestionPipelineDO.builder()
                .name(request.getName())
                .description(request.getDescription())
                .createdBy(UserContext.getUsername())
                .updatedBy(UserContext.getUsername())
                .build();
        pipelineMapper.insert(pipeline);
        saveNodes(pipeline.getId(), request.getNodes());
        return getById(pipeline.getId());
    }

    @Override
    @Transactional
    public IngestionPipelineVO update(String id, IngestionPipelineUpdateRequest request) {
        IngestionPipelineDO pipeline = pipelineMapper.selectById(id);
        if (pipeline == null) {
            throw new IllegalArgumentException("流水线不存在: " + id);
        }
        validateNodes(request.getNodes());
        pipeline.setName(request.getName());
        pipeline.setDescription(request.getDescription());
        pipeline.setUpdatedBy(UserContext.getUsername());
        pipelineMapper.updateById(pipeline);
        jdbcTemplate.update("DELETE FROM t_ingestion_pipeline_node WHERE pipeline_id = ?", id);
        saveNodes(id, request.getNodes());
        return getById(id);
    }

    @Override
    public IngestionPipelineVO getById(String id) {
        IngestionPipelineDO pipeline = pipelineMapper.selectById(id);
        if (pipeline == null) {
            return null;
        }
        List<IngestionPipelineNodeDO> nodes = pipelineNodeMapper.selectList(
                Wrappers.<IngestionPipelineNodeDO>lambdaQuery()
                        .eq(IngestionPipelineNodeDO::getPipelineId, id)
                        .orderByAsc(IngestionPipelineNodeDO::getId));
        return toVo(pipeline, nodes);
    }

    @Override
    public IPage<IngestionPipelineVO> page(int pageNo, int pageSize, String keyword) {
        Page<IngestionPipelineDO> page = pipelineMapper.selectPage(
                new Page<>(pageNo, pageSize),
                Wrappers.<IngestionPipelineDO>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), IngestionPipelineDO::getName, keyword)
                        .orderByDesc(IngestionPipelineDO::getCreateTime));
        return page.convert(pipeline -> {
            List<IngestionPipelineNodeDO> nodes = pipelineNodeMapper.selectList(
                    Wrappers.<IngestionPipelineNodeDO>lambdaQuery()
                            .eq(IngestionPipelineNodeDO::getPipelineId, pipeline.getId()));
            return toVo(pipeline, nodes);
        });
    }

    @Override
    public void delete(String id) {
        pipelineMapper.deleteById(id);
        jdbcTemplate.update("DELETE FROM t_ingestion_pipeline_node WHERE pipeline_id = ?", id);
    }

    private void validateNodes(List<IngestionPipelineNodeRequest> nodes) {
        if (nodes == null || nodes.isEmpty()) {
            throw new IllegalArgumentException("流水线至少需要一个节点");
        }
        List<NodeConfig> configs = new ArrayList<>();
        for (IngestionPipelineNodeRequest node : nodes) {
            IngestionNodeType nodeType = IngestionNodeType.of(node.getNodeType());
            if (nodeType == null) {
                throw new IllegalArgumentException("未知节点类型: " + node.getNodeType());
            }
            configs.add(NodeConfig.builder()
                    .nodeId(node.getNodeId())
                    .nodeType(nodeType)
                    .nextNodeId(node.getNextNodeId())
                    .build());
        }
        PipelineDefinition definition = PipelineDefinition.builder().nodes(configs).build();
        definition.resolveExecutionOrder();
    }

    private void saveNodes(String pipelineId, List<IngestionPipelineNodeRequest> nodes) {
        if (nodes == null) {
            return;
        }
        for (IngestionPipelineNodeRequest node : nodes) {
            pipelineNodeMapper.insert(IngestionPipelineNodeDO.builder()
                    .pipelineId(pipelineId)
                    .nodeId(node.getNodeId())
                    .nodeType(node.getNodeType())
                    .nextNodeId(node.getNextNodeId())
                    .settingsJson(node.getSettings() == null ? null : node.getSettings().toString())
                    .conditionJson(node.getCondition() == null ? null : node.getCondition().toString())
                    .createdBy(UserContext.getUsername())
                    .updatedBy(UserContext.getUsername())
                    .build());
        }
    }

    private IngestionPipelineVO toVo(IngestionPipelineDO pipeline, List<IngestionPipelineNodeDO> nodes) {
        List<IngestionPipelineNodeVO> nodeVos = new ArrayList<>();
        for (IngestionPipelineNodeDO node : nodes) {
            nodeVos.add(IngestionPipelineNodeVO.builder()
                    .id(node.getId())
                    .nodeId(node.getNodeId())
                    .nodeType(node.getNodeType())
                    .settings(parseJson(node.getSettingsJson()))
                    .condition(parseJson(node.getConditionJson()))
                    .nextNodeId(node.getNextNodeId())
                    .build());
        }
        return IngestionPipelineVO.builder()
                .id(pipeline.getId())
                .name(pipeline.getName())
                .description(pipeline.getDescription())
                .createdBy(pipeline.getCreatedBy())
                .nodes(nodeVos)
                .createTime(pipeline.getCreateTime())
                .updateTime(pipeline.getUpdateTime())
                .build();
    }

    private Object parseJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return com.fasterxml.jackson.databind.json.JsonMapper.builder().build().readTree(json);
        } catch (Exception ex) {
            return JSONUtil.parseObj(json);
        }
    }
}
