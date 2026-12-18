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

package com.zhixing.knowledge.controller.vo;

import java.util.Date;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文档分块日志 VO（endpoints.md §5.2 #10）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeDocumentChunkLogVO {

    private String id;

    private String docId;

    private String status;

    private String processMode;

    private String parseProfile;

    private String pipelineId;

    private String pipelineName;

    private Long extractDuration;

    private Long chunkDuration;

    private Long embedDuration;

    private Long persistDuration;

    private Long otherDuration;

    private Long totalDuration;

    private Integer chunkCount;

    private String errorMessage;

    private Date startTime;

    private Date endTime;

    private Date createTime;
}
