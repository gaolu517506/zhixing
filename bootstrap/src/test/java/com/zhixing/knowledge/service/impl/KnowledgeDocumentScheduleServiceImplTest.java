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

package com.zhixing.knowledge.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import com.zhixing.framework.exception.ClientException;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentScheduleExecMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentScheduleMapper;
import com.zhixing.knowledge.schedule.CronScheduleHelper;

/**
 * 文档定时任务服务测试：URL 来源建/改调度行、最小周期校验、非 URL 忽略、
 * sync 不新建、删除联动清理执行记录。
 */
class KnowledgeDocumentScheduleServiceImplTest {

    private final KnowledgeDocumentScheduleMapper scheduleMapper = mock(KnowledgeDocumentScheduleMapper.class);
    private final KnowledgeDocumentScheduleExecMapper scheduleExecMapper =
            mock(KnowledgeDocumentScheduleExecMapper.class);
    private final CronScheduleHelper cronScheduleHelper = new CronScheduleHelper();

    private KnowledgeDocumentScheduleServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new KnowledgeDocumentScheduleServiceImpl(scheduleMapper, scheduleExecMapper, cronScheduleHelper);
        ReflectionTestUtils.setField(service, "scheduleMinIntervalSeconds", 60L);
    }

    private KnowledgeDocumentDO urlDocument(String cron, int scheduleEnabled, int enabled) {
        return KnowledgeDocumentDO.builder()
                .id("doc-1").kbId("kb-1").sourceType("url").scheduleCron(cron)
                .scheduleEnabled(scheduleEnabled).enabled(enabled).build();
    }

    @Test
    @DisplayName("upsertSchedule：URL 来源且表达式合法 → 新建调度行并计算 nextRunTime")
    void upsertCreatesScheduleForUrlDocument() {
        when(scheduleMapper.selectOne(any())).thenReturn(null);

        service.upsertSchedule(urlDocument("0 */5 * * * *", 1, 1));

        ArgumentCaptor<KnowledgeDocumentScheduleDO> captor =
                ArgumentCaptor.forClass(KnowledgeDocumentScheduleDO.class);
        verify(scheduleMapper).insert(captor.capture());
        KnowledgeDocumentScheduleDO inserted = captor.getValue();
        assertThat(inserted.getDocId()).isEqualTo("doc-1");
        assertThat(inserted.getKbId()).isEqualTo("kb-1");
        assertThat(inserted.getCronExpr()).isEqualTo("0 */5 * * * *");
        assertThat(inserted.getEnabled()).isEqualTo(1);
        assertThat(inserted.getNextRunTime()).isNotNull();
    }

    @Test
    @DisplayName("最小周期校验：cron 间隔小于 60 秒抛 ClientException，不落行")
    void upsertRejectsIntervalBelowMinimum() {
        when(scheduleMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.upsertSchedule(urlDocument("0/10 * * * * *", 1, 1)))
                .isInstanceOf(ClientException.class)
                .hasMessageContaining("定时周期不能小于");

        verify(scheduleMapper, never()).insert(any(KnowledgeDocumentScheduleDO.class));
    }

    @Test
    @DisplayName("非 URL 来源与 sync 不新建：file 文档忽略；syncScheduleIfExists 无行则跳过")
    void nonUrlIgnoredAndSyncDoesNotCreate() {
        KnowledgeDocumentDO fileDoc = KnowledgeDocumentDO.builder()
                .id("doc-2").kbId("kb-1").sourceType("file").scheduleEnabled(1)
                .scheduleCron("0 */5 * * * *").enabled(1).build();

        service.upsertSchedule(fileDoc);
        service.syncScheduleIfExists(urlDocument("0 */5 * * * *", 1, 1));

        verify(scheduleMapper, never()).insert(any(KnowledgeDocumentScheduleDO.class));
    }

    @Test
    @DisplayName("deleteByDocId：联动删除执行记录与调度行")
    void deleteRemovesScheduleAndExecRecords() {
        service.deleteByDocId("doc-1");

        verify(scheduleExecMapper).delete(any());
        verify(scheduleMapper).delete(any());
    }
}
