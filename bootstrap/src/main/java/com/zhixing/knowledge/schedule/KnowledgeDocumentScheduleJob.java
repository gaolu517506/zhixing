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
import java.util.List;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.knowledge.config.KnowledgeScheduleProperties;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentScheduleMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时刷新扫描任务：按 scan-delay-ms 周期扫描到期且未被锁定的调度行
 * （enabled=1 且 next_run_time <= now 且无有效锁），逐条交刷新处理器处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeDocumentScheduleJob {

    private final KnowledgeDocumentScheduleMapper scheduleMapper;
    private final ScheduleRefreshProcessor refreshProcessor;
    private final KnowledgeScheduleProperties properties;

    /**
     * 扫描并处理到期调度行。
     */
    @Scheduled(fixedDelayString = "${rag.knowledge.schedule.scan-delay-ms:10000}")
    public void scanAndRefresh() {
        Date now = new Date();
        Page<KnowledgeDocumentScheduleDO> page = new Page<>(1, properties.getBatchSize());
        List<KnowledgeDocumentScheduleDO> due = scheduleMapper.selectPage(page,
                Wrappers.<KnowledgeDocumentScheduleDO>lambdaQuery()
                        .eq(KnowledgeDocumentScheduleDO::getEnabled, 1)
                        .le(KnowledgeDocumentScheduleDO::getNextRunTime, now)
                        .and(wrapper -> wrapper.isNull(KnowledgeDocumentScheduleDO::getLockOwner)
                                .or().lt(KnowledgeDocumentScheduleDO::getLockUntil, now))
                        .orderByAsc(KnowledgeDocumentScheduleDO::getNextRunTime)).getRecords();
        for (KnowledgeDocumentScheduleDO schedule : due) {
            try {
                refreshProcessor.process(schedule);
            } catch (Exception ex) {
                log.warn("定时刷新异常（不中断本轮扫描）：scheduleId={} 原因: {}",
                        schedule.getId(), ex.getMessage());
            }
        }
    }
}
