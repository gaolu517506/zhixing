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

import lombok.Data;

/**
 * 文档更新请求（endpoints.md §5.2 契约字段）。
 */
@Data
public class KnowledgeDocumentUpdateRequest {

    private String docName;

    private String processMode;

    private String ingestionSpec;

    private String pipelineId;

    private String sourceLocation;

    private Integer scheduleEnabled;

    private String scheduleCron;
}
