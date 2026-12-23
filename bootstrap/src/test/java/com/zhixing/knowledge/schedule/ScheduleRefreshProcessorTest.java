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

import com.zhixing.core.ingest.IngestionKernel;
import com.zhixing.core.ingest.IngestionOutcome;
import com.zhixing.ingestion.strategy.fetcher.FetchResult;
import com.zhixing.ingestion.strategy.fetcher.HttpUrlFetcher;
import com.zhixing.knowledge.config.KnowledgeScheduleProperties;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.sink.RelationalChunkSink;
import com.zhixing.rag.core.vector.PgVectorStoreService;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 定时刷新处理器矩阵：锁占用跳过 / 304 etag 短路 / 内容哈希短路 / 变化重摄取 /
 * 摄取失败 / 非 URL 来源 / 文档缺失。
 */
class ScheduleRefreshProcessorTest {

    private final KnowledgeDocumentMapper documentMapper = mock(KnowledgeDocumentMapper.class);
    private final KnowledgeBaseMapper baseMapper = mock(KnowledgeBaseMapper.class);
    private final HttpUrlFetcher httpUrlFetcher = mock(HttpUrlFetcher.class);
    private final IngestionKernel ingestionKernel = mock(IngestionKernel.class);
    private final PgVectorStoreService pgVectorStoreService = mock(PgVectorStoreService.class);
    private final RelationalChunkSink relationalChunkSink = mock(RelationalChunkSink.class);
    private final ScheduleLockManager lockManager = mock(ScheduleLockManager.class);
    private final ScheduleStateManager stateManager = mock(ScheduleStateManager.class);

    private ScheduleRefreshProcessor processor() {
        return new ScheduleRefreshProcessor(documentMapper, baseMapper, httpUrlFetcher, ingestionKernel,
                pgVectorStoreService, relationalChunkSink, lockManager, stateManager,
                new KnowledgeScheduleProperties(), null);
    }

    private KnowledgeDocumentScheduleDO schedule(String docId) {
        return KnowledgeDocumentScheduleDO.builder()
                .id("sched-1").docId(docId).kbId("kb-1").cronExpr("0 */5 * * * *")
                .enabled(1).lastEtag("\"etag-1\"").lastModified("Wed, 17 Dec 2026 00:00:00 GMT")
                .lastContentHash("hash-1").build();
    }

    private KnowledgeDocumentDO document(String sourceType) {
        return KnowledgeDocumentDO.builder()
                .id("doc-1").kbId("kb-1").docName("a.md").fileType("md")
                .sourceType(sourceType).sourceLocation("http://127.0.0.1:18080/a.md")
                .status("success").chunkCount(1).build();
    }

    @Test
    @DisplayName("锁被占用：直接返回 locked，不抓取不摄取不动状态")
    void lockedSkipsEverything() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(false);
        String status = processor().process(schedule("doc-1"));
        assertThat(status).isEqualTo("locked");
        verify(documentMapper, never()).selectById(anyString());
        verify(stateManager, never()).finish(any());
    }

    @Test
    @DisplayName("304 未修改：etag 短路 not_modified，不调用摄取，释放锁")
    void notModifiedShortCircuits() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(true);
        when(documentMapper.selectById("doc-1")).thenReturn(document("url"));
        when(httpUrlFetcher.fetchConditional(any(), any(), any()))
                .thenReturn(FetchResult.builder().notModified(true).etag("\"etag-1\"").build());

        String status = processor().process(schedule("doc-1"));

        assertThat(status).isEqualTo("not_modified");
        verify(ingestionKernel, never()).ingest(any(), any(), any(), any(), any());
        verify(lockManager, times(1)).unlock(anyString(), anyString());
        ArgumentCaptor<ScheduleStateContext> captor = ArgumentCaptor.forClass(ScheduleStateContext.class);
        verify(stateManager).finish(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("not_modified");
        assertThat(captor.getValue().getMessage()).contains("304");
    }

    @Test
    @DisplayName("内容哈希相同：哈希短路 not_modified，不调用摄取")
    void sameHashShortCircuits() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(true);
        when(documentMapper.selectById("doc-1")).thenReturn(document("url"));
        when(httpUrlFetcher.fetchConditional(any(), any(), any()))
                .thenReturn(FetchResult.builder().notModified(false).content("x".getBytes())
                        .contentHash("hash-1").etag("\"etag-1\"").fileType("md").build());

        String status = processor().process(schedule("doc-1"));

        assertThat(status).isEqualTo("not_modified");
        verify(ingestionKernel, never()).ingest(any(), any(), any(), any(), any());
        ArgumentCaptor<ScheduleStateContext> captor = ArgumentCaptor.forClass(ScheduleStateContext.class);
        verify(stateManager).finish(captor.capture());
        assertThat(captor.getValue().getMessage()).contains("哈希");
    }

    @Test
    @DisplayName("内容变化：重新摄取成功，回填文档状态与 chunkCount")
    void changedContentReingests() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(true);
        KnowledgeDocumentDO document = document("url");
        when(documentMapper.selectById("doc-1")).thenReturn(document);
        when(httpUrlFetcher.fetchConditional(any(), any(), any()))
                .thenReturn(FetchResult.builder().notModified(false).content("new".getBytes())
                        .contentHash("hash-2").etag("\"etag-2\"").fileType("md").build());
        when(ingestionKernel.ingest(any(), any(), any(), any(), any()))
                .thenReturn(IngestionOutcome.builder().chunkCount(3).build());

        String status = processor().process(schedule("doc-1"));

        assertThat(status).isEqualTo("success");
        verify(ingestionKernel, times(1)).ingest(any(), any(), any(), any(), any());
        verify(documentMapper).updateById(document);
        assertThat(document.getStatus()).isEqualTo("success");
        assertThat(document.getChunkCount()).isEqualTo(3);
        verify(lockManager, times(1)).unlock(anyString(), anyString());
    }

    @Test
    @DisplayName("摄取失败：failed 状态透传错误信息")
    void ingestFailureMarksFailed() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(true);
        when(documentMapper.selectById("doc-1")).thenReturn(document("url"));
        when(httpUrlFetcher.fetchConditional(any(), any(), any()))
                .thenReturn(FetchResult.builder().notModified(false).content("x".getBytes())
                        .contentHash("hash-2").fileType("md").build());
        when(ingestionKernel.ingest(any(), any(), any(), any(), any()))
                .thenReturn(IngestionOutcome.failed("解析失败：坏文件"));

        String status = processor().process(schedule("doc-1"));

        assertThat(status).isEqualTo("failed");
        ArgumentCaptor<ScheduleStateContext> captor = ArgumentCaptor.forClass(ScheduleStateContext.class);
        verify(stateManager).finish(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("failed");
        assertThat(captor.getValue().getMessage()).contains("解析失败");
    }

    @Test
    @DisplayName("非 URL 来源 / 文档缺失：failed 且不抓取")
    void nonUrlOrMissingDocFails() {
        when(lockManager.tryLock(anyString(), anyString(), anyInt())).thenReturn(true);
        when(documentMapper.selectById("doc-1")).thenReturn(document("file"));
        assertThat(processor().process(schedule("doc-1"))).isEqualTo("failed");
        verify(httpUrlFetcher, never()).fetchConditional(any(), any(), any());

        when(documentMapper.selectById("doc-1")).thenReturn(null);
        assertThat(processor().process(schedule("doc-1"))).isEqualTo("failed");
    }
}
