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

package com.zhixing.knowledge.dao.entity;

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
 * 知识库文档表 t_knowledge_document：process_mode ∈ chunk/pipeline，
 * status ∈ pending/running/success/failed，source_type ∈ file/url；
 * ingestion_spec 为文档级摄取配置（解析档位 + 分块预算），JSONB 列经 TypeHandler 承载。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_knowledge_document", autoResultMap = true)
public class KnowledgeDocumentDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 知识库ID */
    private String kbId;

    /** 文档名称 */
    private String docName;

    /** 是否启用 1：启用 0：禁用 */
    private Integer enabled;

    /** 分块数量 */
    private Integer chunkCount;

    /** 文件存储路径 */
    private String fileUrl;

    /** 文件类型 */
    private String fileType;

    /** 真实 MIME 类型 */
    private String mimeType;

    /** 文件大小（字节） */
    private Long fileSize;

    /** 处理模式：chunk/pipeline */
    private String processMode;

    /** 状态：pending/running/success/failed */
    private String status;

    /** 来源类型：file/url */
    private String sourceType;

    /** 来源地址 */
    private String sourceLocation;

    /** 是否启用定时刷新 */
    private Integer scheduleEnabled;

    /** 定时表达式 */
    private String scheduleCron;

    /** 文档级摄取配置：解析档位 + 分块预算 */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String ingestionSpec;

    /** Pipeline ID */
    private String pipelineId;

    /** 创建人 */
    private String createdBy;

    /** 修改人 */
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
