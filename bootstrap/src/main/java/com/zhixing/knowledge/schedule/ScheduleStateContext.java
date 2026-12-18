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

package com.zhixing.knowledge.schedule;

import java.util.Date;

import com.zhixing.ingestion.strategy.fetcher.FetchResult;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 单次刷新执行的状态上下文：调度行 + 文档行 + 抓取结果 + 结论（status/message）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScheduleStateContext {

    /** 调度行 */
    private KnowledgeDocumentScheduleDO schedule;

    /** 文档行 */
    private KnowledgeDocumentDO document;

    /** 本轮开始时间 */
    private Date startedAt;

    /** 抓取结果（成功抓到内容或 304 短路） */
    private FetchResult fetchResult;

    /** 执行结论：success / not_modified / failed */
    private String status;

    /** 结论消息 */
    private String message;

    /** 本轮摄取分块数 */
    private Integer chunkCount;
}
