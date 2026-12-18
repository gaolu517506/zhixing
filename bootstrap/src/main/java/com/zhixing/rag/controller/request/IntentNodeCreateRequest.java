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

import java.util.List;

import lombok.Data;

/**
 * 意图树节点创建请求（endpoints.md §6 逐字段契约）。
 */
@Data
public class IntentNodeCreateRequest {

    private String kbId;
    private List<String> collectionNames;
    private String intentCode;
    private String name;
    private Integer level;
    private String parentCode;
    private String description;
    private List<String> examples;
    private String mcpToolId;
    private Integer topK;
    private Integer kind;
    private Integer sortOrder;
    private Integer enabled;
    private String promptSnippet;
    private String promptTemplate;
    private String paramPromptTemplate;
}
