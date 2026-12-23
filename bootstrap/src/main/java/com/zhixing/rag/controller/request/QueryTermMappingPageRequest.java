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

package com.zhixing.rag.controller.request;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import lombok.Data;

/**
 * 词映射分页查询请求（endpoints.md §0.10：继承 Page，GET query 绑定 current/size；
 * 车道表跨包例外：随 QueryTermMappingController 同轨）。
 */
@Data
public class QueryTermMappingPageRequest extends Page {

    /** 关键词（支持匹配 sourceTerm/targetTerm） */
    private String keyword;
}
