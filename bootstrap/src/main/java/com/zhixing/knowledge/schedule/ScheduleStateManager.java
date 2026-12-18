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
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleExecDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentScheduleExecMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentScheduleMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * 调度状态落库器：统一回写 schedule 行（last_run_time/last_status/last_error/
 * last_success_time/last_etag/last_modified/last_content_hash/next_run_time）
 * 并追加一条 schedule_exec 执行记录。
 */
@Component
@RequiredArgsConstructor
public class ScheduleStateManager {

    private final KnowledgeDocumentScheduleMapper scheduleMapper;
    private final KnowledgeDocumentScheduleExecMapper execMapper;
    private final CronScheduleHelper cronHelper;

    /**
     * 落库本轮结论（end 时间取当前时刻）。
     */
    public void finish(ScheduleStateContext context) {
        Date now = new Date();
        finish(context, now);
    }

    /**
     * 落库本轮结论。
     */
    public void finish(ScheduleStateContext context, Date now) {
        KnowledgeDocumentScheduleDO schedule = context.getSchedule();
        FetchResult fetch = context.getFetchResult();
        boolean success = "success".equals(context.getStatus()) || "not_modified".equals(context.getStatus());

        schedule.setLastRunTime(now);
        schedule.setLastStatus(context.getStatus());
        schedule.setLastError("failed".equals(context.getStatus()) ? context.getMessage() : null);
        if (success) {
            schedule.setLastSuccessTime(now);
        }
        if (fetch != null) {
            if (fetch.getEtag() != null) {
                schedule.setLastEtag(fetch.getEtag());
            }
            if (fetch.getLastModified() != null) {
                schedule.setLastModified(fetch.getLastModified());
            }
            if (fetch.getContentHash() != null) {
                schedule.setLastContentHash(fetch.getContentHash());
            }
        }
        if (schedule.getCronExpr() != null && !schedule.getCronExpr().isBlank()) {
            Date next = cronHelper.nextTime(schedule.getCronExpr(), now);
            if (next != null) {
                schedule.setNextRunTime(next);
            }
        }
        scheduleMapper.updateById(schedule);

        execMapper.insert(KnowledgeDocumentScheduleExecDO.builder()
                .scheduleId(schedule.getId())
                .docId(schedule.getDocId())
                .kbId(schedule.getKbId())
                .status(context.getStatus())
                .message(context.getMessage())
                .startTime(context.getStartedAt())
                .endTime(now)
                .fileName(fetch == null ? null : fetch.getFileName())
                .fileSize(fetch == null || fetch.getContent() == null ? null : (long) fetch.getContent().length)
                .contentHash(fetch == null ? null : fetch.getContentHash())
                .etag(fetch == null ? null : fetch.getEtag())
                .lastModified(fetch == null ? null : fetch.getLastModified())
                .build());
    }
}
