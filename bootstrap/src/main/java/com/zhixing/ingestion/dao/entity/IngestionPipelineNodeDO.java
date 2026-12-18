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
 * 摄取流水线节点表 t_ingestion_pipeline_node：(pipeline_id, node_id, deleted) 唯一，
 * next_node_id 形成链表；settings_json / condition_json JSONB 列经 TypeHandler 承载。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_ingestion_pipeline_node", autoResultMap = true)
public class IngestionPipelineNodeDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 流水线ID */
    private String pipelineId;

    /** 节点标识（同一流水线内唯一） */
    private String nodeId;

    /** 节点类型 */
    private String nodeType;

    /** 下一个节点ID */
    private String nextNodeId;

    /** 节点配置 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String settingsJson;

    /** 条件 JSON */
    @TableField(typeHandler = JsonbTypeHandler.class)
    private String conditionJson;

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
