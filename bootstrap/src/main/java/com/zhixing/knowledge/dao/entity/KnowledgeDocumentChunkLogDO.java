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
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 知识库文档分块日志表 t_knowledge_document_chunk_log：分块流水日志，
 * extract/chunk/embed/persist/total 五段计时（毫秒），parse_profile 为解析档位；无逻辑删除列。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_knowledge_document_chunk_log")
public class KnowledgeDocumentChunkLogDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 文档ID */
    private String docId;

    /** 状态 */
    private String status;

    /** 处理模式 */
    private String processMode;

    /** 解析档位 */
    private String parseProfile;

    /** Pipeline ID */
    private String pipelineId;

    /** 提取耗时（毫秒） */
    private Long extractDuration;

    /** 分块耗时（毫秒） */
    private Long chunkDuration;

    /** 向量化耗时（毫秒） */
    private Long embedDuration;

    /** DB 持久化耗时（毫秒） */
    private Long persistDuration;

    /** 总耗时（毫秒） */
    private Long totalDuration;

    /** 分块数量 */
    private Integer chunkCount;

    /** 错误信息 */
    private String errorMessage;

    /** 开始时间 */
    private Date startTime;

    /** 结束时间 */
    private Date endTime;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
