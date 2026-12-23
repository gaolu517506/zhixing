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

import java.util.Map;

import com.zhixing.ingestion.domain.enums.SourceType;

import lombok.Data;

/**
 * 文档来源请求（endpoints.md §10.2）：摄取任务创建请求的 source 字段，
 * 承接来源类型、位置、文件名与访问凭证；车道表跨包例外（v1.1.5 归存储补遗）。
 */
@Data
public class DocumentSourceRequest {

    /** 来源类型（file/url/feishu） */
    private SourceType type;

    /** 访问位置（文件路径 / URL / 第三方平台资源标识） */
    private String location;

    /** 文件名 */
    private String fileName;

    /** 访问凭证（API Token、账密等键值对） */
    private Map<String, String> credentials;
}
