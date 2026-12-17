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
 * 关键词归一化映射表 t_query_term_mapping：match_type 1 精确 / 2 模糊，priority 默认 100。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@TableName("t_query_term_mapping")
public class QueryTermMappingDO {

    /** ID */
    @TableId(type = IdType.ASSIGN_ID)
    private String id;

    /** 领域 */
    private String domain;

    /** 源词 */
    private String sourceTerm;

    /** 目标词 */
    private String targetTerm;

    /** 匹配类型 1：精确 2：模糊 */
    private Integer matchType;

    /** 优先级 */
    private Integer priority;

    /** 是否启用 */
    private Integer enabled;

    /** 备注 */
    private String remark;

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
