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

package com.zhixing.rag.dao.entity;

import java.util.Date;
import java.util.List;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.zhixing.knowledge.dao.handler.StringListTypeHandler;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 意图树节点配置表 t_intent_node：level 0=DOMAIN/1=CATEGORY/2=TOPIC，
 * kind 0=RAG 知识库/1=SYSTEM（mcp_tool_id 服务于 MCP 模式）；
 * collection_name 仅保留兼容旧版本（后续删除），新逻辑以 collection_names 为准；
 * examples 为 TEXT 存 JSON 数组字符串，实体用普通 String 承载（服务层解析）；
 * collection_names JSONB 列经 TypeHandler 承载。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName(value = "t_intent_node", autoResultMap = true)
public class IntentNodeDO {

    /** 自增主键 */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 知识库ID */
    private String kbId;

    /** 业务唯一标识 */
    private String intentCode;

    /** 展示名称 */
    private String name;

    /** 层级 0：DOMAIN 1：CATEGORY 2：TOPIC */
    private Integer level;

    /** 父节点标识 */
    private String parentCode;

    /** 语义描述 */
    private String description;

    /** 示例问题 */
    private String examples;

    /** 兼容旧版本，后续删除 */
    private String collectionName;

    /** 知识库 Collection 集合 */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> collectionNames;

    /** 知识库检索 TopK */
    private Integer topK;

    /** MCP 工具 ID */
    private String mcpToolId;

    /** 类型 0：RAG 知识库类 1：SYSTEM 系统交互类 */
    private Integer kind;

    /** 提示词片段 */
    private String promptSnippet;

    /** 提示词模板 */
    private String promptTemplate;

    /** 参数提取提示词模板（MCP 模式专属） */
    private String paramPromptTemplate;

    /** 排序字段 */
    private Integer sortOrder;

    /** 是否启用 1：启用 0：禁用 */
    private Integer enabled;

    /** 创建人 */
    private String createBy;

    /** 修改人 */
    private String updateBy;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    /** 修改时间 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;

    /** 是否删除 0：正常 1：删除 */
    @TableLogic
    private Integer deleted;
}
