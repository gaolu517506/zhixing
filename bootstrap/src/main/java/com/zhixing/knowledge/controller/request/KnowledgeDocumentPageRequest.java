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

package com.zhixing.knowledge.controller.request;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import lombok.Data;

/**
 * 文档分页查询请求（endpoints.md §0.10：继承 Page，GET query 绑定 current/size）。
 */
@Data
public class KnowledgeDocumentPageRequest extends Page {

    /** 分块状态过滤（pending/running/success/failed，可空） */
    private String status;

    /** 文档名称关键词（支持模糊匹配，可空） */
    private String keyword;
}
