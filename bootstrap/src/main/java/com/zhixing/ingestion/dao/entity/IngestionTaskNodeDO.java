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

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 摄取任务节点表 t_ingestion_task_node：output_json 为 TEXT（非 JSONB），
 * 实体用普通 String 承载全量节点输出 JSON。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_ingestion_task_node")
public class IngestionTaskNodeDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 任务ID */
    private String taskId;

    /** 流水线ID */
    private String pipelineId;

    /** 节点标识 */
    private String nodeId;

    /** 节点类型 */
    private String nodeType;

    /** 节点顺序 */
    private Integer nodeOrder;

    /** 节点状态 */
    private String status;

    /** 执行耗时（毫秒） */
    private Long durationMs;

    /** 节点消息 */
    private String message;

    /** 错误信息 */
    private String errorMessage;

    /** 节点输出 JSON（全量） */
    private String outputJson;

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
