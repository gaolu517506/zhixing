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
 * 知识库文档定时刷新任务表 t_knowledge_document_schedule：doc_id 唯一（uk_doc_id），
 * last_etag/last_modified/last_content_hash 支持增量拉取，
 * lock_owner + lock_until 实现分布式锁；无逻辑删除列。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_knowledge_document_schedule")
public class KnowledgeDocumentScheduleDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 文档ID */
    private String docId;

    /** 知识库ID */
    private String kbId;

    /** Cron 表达式 */
    private String cronExpr;

    /** 是否启用 */
    private Integer enabled;

    /** 下次执行时间 */
    private Date nextRunTime;

    /** 上次执行时间 */
    private Date lastRunTime;

    /** 上次成功时间 */
    private Date lastSuccessTime;

    /** 上次状态 */
    private String lastStatus;

    /** 上次错误 */
    private String lastError;

    /** 上次 ETag */
    private String lastEtag;

    /** 上次修改时间 */
    private String lastModified;

    /** 上次内容哈希 */
    private String lastContentHash;

    /** 锁持有者 */
    private String lockOwner;

    /** 锁过期时间 */
    private Date lockUntil;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    /** 更新时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
