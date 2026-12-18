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

package com.zhixing.ingestion.dao.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zhixing.knowledge.dao.handler.JsonbTypeHandler;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 摄取任务表 t_ingestion_task：status 有独立索引；
 * logs_json / metadata_json JSONB 列经 TypeHandler 承载。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_ingestion_task", autoResultMap = true)
public class IngestionTaskDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 流水线ID */
    private String pipelineId;

    /** 来源类型 */
    private String sourceType;

    /** 来源地址或 URL */
    private String sourceLocation;

    /** 原始文件名 */
    private String sourceFileName;

    /** 任务状态 */
    private String status;

    /** 分块数量 */
    private Integer chunkCount;

    /** 错误信息 */
    private String errorMessage;

    /** 节点日志 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String logsJson;

    /** 扩展元数据 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String metadataJson;

    /** 开始时间 */
    private Date startedAt;

    /** 完成时间 */
    private Date completedAt;

    /** 创建人 */
    private String createdBy;

    /** 更新人 */
    private String updatedBy;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;

    /** 是否删除 0：正常 1：删除 */
    @TableLogic
    private Integer deleted;
}
