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

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.ingestion.controller.request.IngestionTaskCreateRequest;
import com.zhixing.ingestion.controller.vo.IngestionTaskNodeVO;
import com.zhixing.ingestion.controller.vo.IngestionTaskVO;
import com.zhixing.ingestion.dao.entity.IngestionPipelineDO;
import com.zhixing.ingestion.dao.entity.IngestionPipelineNodeDO;
import com.zhixing.ingestion.dao.entity.IngestionTaskDO;
import com.zhixing.ingestion.dao.entity.IngestionTaskNodeDO;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineMapper;
import com.zhixing.ingestion.dao.mapper.IngestionPipelineNodeMapper;
import com.zhixing.ingestion.dao.mapper.IngestionTaskMapper;
import com.zhixing.ingestion.dao.mapper.IngestionTaskNodeMapper;
import com.zhixing.ingestion.domain.context.DocumentSource;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.context.NodeLog;
import com.zhixing.ingestion.domain.context.StructuredDocument;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.enums.IngestionStatus;
import com.zhixing.ingestion.domain.enums.SourceType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.pipeline.PipelineDefinition;
import com.zhixing.ingestion.domain.result.IngestionResult;
import com.zhixing.ingestion.engine.IngestionEngine;
import com.zhixing.ingestion.service.IngestionTaskService;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * 采集任务服务实现：任务行创建（RUNNING）→ 引擎同步执行 → 回填终态
 * （status/chunk_count/error_message/logs_json/metadata_json/completed_at）。
 */
@Service
@RequiredArgsConstructor
public class IngestionTaskServiceImpl implements IngestionTaskService {

    private final IngestionPipelineMapper pipelineMapper;
    private final IngestionPipelineNodeMapper pipelineNodeMapper;
    private final IngestionTaskMapper taskMapper;
    private final IngestionTaskNodeMapper taskNodeMapper;
    private final IngestionEngine ingestionEngine;

    @Override
    public IngestionResult create(IngestionTaskCreateRequest request, String operatorId) {
        if (request.getPipelineId() == null || request.getPipelineId().isBlank()) {
            throw new IllegalArgumentException("pipelineId 必填");
        }
        if (request.getSource() == null || request.getSource().getType() == null) {
            throw new IllegalArgumentException("source 必填");
        }
        SourceType sourceType = SourceType.of(request.getSource().getType());
        if (sourceType == null) {
            throw new IllegalArgumentException("未知来源类型: " + request.getSource().getType());
        }
        DocumentSource source = DocumentSource.builder()
                .type(sourceType)
                .location(request.getSource().getLocation())
                .fileName(request.getSource().getFileName())
                .credentials(request.getSource().getCredentials())
                .build();
        Map<String, Object> metadata = new LinkedHashMap<>();
        if (request.getMetadata() != null) {
            metadata.putAll(request.getMetadata());
        }
        IngestionContext context = IngestionContext.builder()
                .source(source)
                .document(new StructuredDocument())
                .metadata(metadata)
                .build();
        return runPipeline(request.getPipelineId(), context, operatorId);
    }

    @Override
    public IngestionResult upload(String pipelineId, MultipartFile file, String operatorId) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("上传文件不能为空");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception ex) {
            throw new IllegalStateException("文件读取失败: " + ex.getMessage(), ex);
        }
        String safeName = sanitizeFileName(file.getOriginalFilename());
        int dot = safeName.lastIndexOf('.');
        String fileType = dot >= 0 ? safeName.substring(dot + 1).toLowerCase() : "txt";
        StructuredDocument document = new StructuredDocument();
        document.setRawBytes(bytes);
        document.setFileName(safeName);
        document.setFileType(fileType);
        IngestionContext context = IngestionContext.builder()
                .source(DocumentSource.builder()
                        .type(SourceType.FILE)
                        .location(safeName)
                        .fileName(safeName)
                        .build())
                .document(document)
                .metadata(new LinkedHashMap<>())
                .build();
        return runPipeline(pipelineId, context, operatorId);
    }

    /**
     * 上传文件名清洗：仅保留最后一段文件名（剥离任何路径成分）。
     */
    private String sanitizeFileName(String original) {
        if (original == null || original.isBlank()) {
            return "upload.bin";
        }
        String leaf = Paths.get(original.replace('\\', '/')).getFileName().toString();
        return leaf.isBlank() ? "upload.bin" : leaf;
    }

    @Override
    public IngestionTaskVO getTask(String id) {
        IngestionTaskDO task = taskMapper.selectById(id);
        return task == null ? null : toVo(task);
    }

    @Override
    public List<IngestionTaskNodeVO> listNodes(String taskId) {
        List<IngestionTaskNodeDO> nodes = taskNodeMapper.selectList(
                Wrappers.<IngestionTaskNodeDO>lambdaQuery()
                        .eq(IngestionTaskNodeDO::getTaskId, taskId)
                        .orderByAsc(IngestionTaskNodeDO::getNodeOrder));
        List<IngestionTaskNodeVO> result = new ArrayList<>();
        for (IngestionTaskNodeDO node : nodes) {
            result.add(IngestionTaskNodeVO.builder()
                    .id(node.getId())
                    .taskId(node.getTaskId())
                    .pipelineId(node.getPipelineId())
                    .nodeId(node.getNodeId())
                    .nodeType(node.getNodeType())
                    .nodeOrder(node.getNodeOrder())
                    .status(node.getStatus())
                    .durationMs(node.getDurationMs())
                    .message(node.getMessage())
                    .errorMessage(node.getErrorMessage())
                    .output(parseOutput(node.getOutputJson()))
                    .createTime(node.getCreateTime())
                    .updateTime(node.getUpdateTime())
                    .build());
        }
        return result;
    }

    @Override
    public IPage<IngestionTaskVO> page(int pageNo, int pageSize, String status) {
        Page<IngestionTaskDO> page = taskMapper.selectPage(new Page<>(pageNo, pageSize),
                Wrappers.<IngestionTaskDO>lambdaQuery()
                        .eq(status != null && !status.isBlank(), IngestionTaskDO::getStatus, status)
                        .orderByDesc(IngestionTaskDO::getCreateTime));
        return page.convert(this::toVo);
    }

    /**
     * 执行流水线（任务行已插入 RUNNING → 引擎执行 → 回填终态）。
     */
    private IngestionResult runPipeline(String pipelineId, IngestionContext context, String operatorId) {
        IngestionPipelineDO pipeline = pipelineMapper.selectById(pipelineId);
        if (pipeline == null) {
            throw new IllegalArgumentException("流水线不存在: " + pipelineId);
        }
        PipelineDefinition definition = loadDefinition(pipeline);
        IngestionTaskDO task = IngestionTaskDO.builder()
                .pipelineId(pipelineId)
                .sourceType(context.getSource().getType().lower())
                .sourceLocation(context.getSource().getLocation())
                .sourceFileName(context.getSource().getFileName())
                .status(IngestionStatus.RUNNING.lower())
                .chunkCount(0)
                .startedAt(new Date())
                .createdBy(operatorId)
                .updatedBy(operatorId)
                .build();
        taskMapper.insert(task);
        context.setTaskId(task.getId());
        context.setPipelineId(pipelineId);

        IngestionResult result = ingestionEngine.run(definition, context);

        boolean success = result.getStatus() == IngestionStatus.SUCCESS;
        task = taskMapper.selectById(task.getId());
        task.setStatus(result.getStatus().lower());
        task.setChunkCount(result.getChunkCount() == null ? 0 : result.getChunkCount());
        if (!success) {
            task.setErrorMessage(result.getMessage());
        }
        task.setLogsJson(JSONUtil.toJsonStr(context.getLogs()));
        task.setMetadataJson(JSONUtil.toJsonStr(context.getMetadata()));
        task.setCompletedAt(new Date());
        taskMapper.updateById(task);
        result.setTaskId(task.getId());
        return result;
    }

    private PipelineDefinition loadDefinition(IngestionPipelineDO pipeline) {
        List<IngestionPipelineNodeDO> nodes = pipelineNodeMapper.selectList(
                Wrappers.<IngestionPipelineNodeDO>lambdaQuery()
                        .eq(IngestionPipelineNodeDO::getPipelineId, pipeline.getId())
                        .orderByAsc(IngestionPipelineNodeDO::getId));
        List<NodeConfig> configs = new ArrayList<>();
        for (IngestionPipelineNodeDO node : nodes) {
            IngestionNodeType type = IngestionNodeType.of(node.getNodeType());
            if (type == null) {
                throw new IllegalStateException("流水线含未知节点类型: " + node.getNodeType());
            }
            configs.add(NodeConfig.builder()
                    .nodeId(node.getNodeId())
                    .nodeType(type)
                    .settings(parseMap(node.getSettingsJson()))
                    .condition(parseMap(node.getConditionJson()))
                    .nextNodeId(node.getNextNodeId())
                    .build());
        }
        return PipelineDefinition.builder()
                .pipelineId(pipeline.getId())
                .name(pipeline.getName())
                .nodes(configs)
                .build();
    }

    private IngestionTaskVO toVo(IngestionTaskDO task) {
        List<NodeLog> logs = new ArrayList<>();
        if (task.getLogsJson() != null && !task.getLogsJson().isBlank()) {
            try {
                logs = JSONUtil.toList(JSONUtil.parseArray(task.getLogsJson()), NodeLog.class);
            } catch (Exception ignored) {
                // 日志脏数据按空处理
            }
        }
        return IngestionTaskVO.builder()
                .id(task.getId())
                .pipelineId(task.getPipelineId())
                .sourceType(task.getSourceType())
                .sourceLocation(task.getSourceLocation())
                .sourceFileName(task.getSourceFileName())
                .status(task.getStatus())
                .chunkCount(task.getChunkCount())
                .errorMessage(task.getErrorMessage())
                .logs(logs)
                .metadata(parseMap(task.getMetadataJson()))
                .startedAt(task.getStartedAt())
                .completedAt(task.getCompletedAt())
                .createdBy(task.getCreatedBy())
                .createTime(task.getCreateTime())
                .updateTime(task.getUpdateTime())
                .build();
    }

    private Map<String, Object> parseMap(String json) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (json == null || json.isBlank()) {
            return result;
        }
        try {
            result.putAll(JSONUtil.parseObj(json));
        } catch (Exception ignored) {
            // 脏 JSON 按空处理
        }
        return result;
    }

    private Map<String, Object> parseOutput(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            Map<String, Object> result = new LinkedHashMap<>();
            result.putAll(JSONUtil.parseObj(json));
            return result;
        } catch (Exception ex) {
            return null;
        }
    }
}
