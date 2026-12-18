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
 * 知识库文档上传请求（endpoints.md §5.2 #2 form 字段契约）。
 */
@Data
public class KnowledgeDocumentUploadRequest {

    /** 来源类型（file/url/feishu） */
    private String sourceType;

    /** URL/飞书来源的地址 */
    private String sourceLocation;

    /** 定时摄取开关 */
    private Boolean scheduleEnabled;

    /** cron 表达式 */
    private String scheduleCron;

    /** 处理模式 */
    private String processMode;

    /** 摄取配置 JSON（结构见 ingestion-spec-schema 端点） */
    private String ingestionSpec;

    /** 关联流水线 ID */
    private String pipelineId;
}
