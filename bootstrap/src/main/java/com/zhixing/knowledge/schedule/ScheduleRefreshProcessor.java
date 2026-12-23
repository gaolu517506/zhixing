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
import java.util.UUID;

import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.ingest.DocumentRef;
import com.zhixing.core.ingest.IngestionKernel;
import com.zhixing.core.ingest.IngestionOutcome;
import com.zhixing.core.ingest.IngestionSpec;
import com.zhixing.ingestion.strategy.fetcher.FetchResult;
import com.zhixing.ingestion.strategy.fetcher.HttpUrlFetcher;
import com.zhixing.knowledge.config.KnowledgeScheduleProperties;
import com.zhixing.knowledge.dao.entity.KnowledgeBaseDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeBaseMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.sink.RelationalChunkSink;
import com.zhixing.knowledge.support.IngestionSpecCodec;
import com.zhixing.rag.core.vector.PgVectorStoreService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 定时刷新处理器：单条 schedule 的增量刷新（锁 → 条件抓取 → etag/哈希短路 →
 * 变化时重新摄取 → 状态落库 + 执行记录）。
 * 短路语义：304 或 etag 相同或内容哈希相同则不重新摄取，记录 not_modified 执行记录。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduleRefreshProcessor {

    private final KnowledgeDocumentMapper documentMapper;
    private final KnowledgeBaseMapper baseMapper;
    private final HttpUrlFetcher httpUrlFetcher;
    private final IngestionKernel ingestionKernel;
    private final PgVectorStoreService pgVectorStoreService;
    private final RelationalChunkSink relationalChunkSink;
    private final ScheduleLockManager lockManager;
    private final ScheduleStateManager stateManager;
    private final KnowledgeScheduleProperties properties;
    private final JdbcTemplate jdbcTemplate;

    /**
     * 处理一条到期的调度行；返回执行结论串（locked/success/not_modified/failed）。
     */
    public String process(KnowledgeDocumentScheduleDO schedule) {
        String owner = "scheduler-" + UUID.randomUUID();
        if (!lockManager.tryLock(schedule.getId(), owner, properties.getLockSeconds())) {
            log.info("调度行锁被占用，跳过本次刷新：scheduleId={}", schedule.getId());
            return "locked";
        }
        try {
            return doProcess(schedule);
        } finally {
            lockManager.unlock(schedule.getId(), owner);
        }
    }

    private String doProcess(KnowledgeDocumentScheduleDO schedule) {
        Date startedAt = new Date();
        ScheduleStateContext context = ScheduleStateContext.builder()
                .schedule(schedule)
                .startedAt(startedAt)
                .build();
        try {
            KnowledgeDocumentDO document = documentMapper.selectById(schedule.getDocId());
            if (document == null) {
                return finishFailed(context, "关联文档不存在: " + schedule.getDocId());
            }
            context.setDocument(document);
            if (!"url".equalsIgnoreCase(document.getSourceType())
                    || document.getSourceLocation() == null
                    || document.getSourceLocation().isBlank()) {
                return finishFailed(context, "当前仅支持 URL 来源文档的定时刷新");
            }

            FetchResult fetch = httpUrlFetcher.fetchConditional(
                    com.zhixing.ingestion.domain.context.DocumentSource.builder()
                            .location(document.getSourceLocation())
                            .fileName(document.getDocName())
                            .build(),
                    schedule.getLastEtag(),
                    schedule.getLastModified());
            context.setFetchResult(fetch);

            if (Boolean.TRUE.equals(fetch.getNotModified())) {
                context.setStatus("not_modified");
                context.setMessage("ETag/Last-Modified 未变化（304），跳过摄取");
                log.info("ETag 短路：scheduleId={} docId={} etag={} —— 跳过摄取",
                        schedule.getId(), schedule.getDocId(), schedule.getLastEtag());
                stateManager.finish(context);
                return "not_modified";
            }
            if (fetch.getContentHash() != null
                    && fetch.getContentHash().equals(schedule.getLastContentHash())) {
                context.setStatus("not_modified");
                context.setMessage("内容哈希未变化，跳过摄取");
                log.info("哈希短路：scheduleId={} docId={} hash={} —— 跳过摄取",
                        schedule.getId(), schedule.getDocId(), fetch.getContentHash());
                stateManager.finish(context);
                return "not_modified";
            }

            IngestionOutcome outcome = reingest(document, fetch);
            if (outcome.getErrorMessage() != null) {
                return finishFailed(context, outcome.getErrorMessage());
            }
            document.setStatus("success");
            document.setChunkCount(outcome.getChunkCount());
            documentMapper.updateById(document);
            context.setStatus("success");
            context.setChunkCount(outcome.getChunkCount());
            context.setMessage("刷新摄取完成 chunkCount=" + outcome.getChunkCount());
            stateManager.finish(context);
            log.info("刷新摄取完成：scheduleId={} docId={} chunkCount={}",
                    schedule.getId(), schedule.getDocId(), outcome.getChunkCount());
            return "success";
        } catch (Exception ex) {
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            log.info("刷新失败：scheduleId={} docId={} 原因: {}", schedule.getId(), schedule.getDocId(), message);
            context.setStatus("failed");
            context.setMessage(message);
            stateManager.finish(context);
            return "failed";
        }
    }

    private IngestionOutcome reingest(KnowledgeDocumentDO document, FetchResult fetch) {
        KnowledgeBaseDO knowledgeBase = baseMapper.selectById(document.getKbId());
        String collectionName = knowledgeBase == null ? "zhixing_default_store" : knowledgeBase.getCollectionName();
        IngestionSpec spec = IngestionSpecCodec.decode(document.getIngestionSpec());
        if (spec == null) {
            spec = IngestionSpec.builder()
                    .parseProfile("STANDARD")
                    .chunkBudget(ChunkBudget.defaults())
                    .build();
        } else if (spec.getParseProfile() == null) {
            spec.setParseProfile("STANDARD");
        }
        DocumentRef ref = DocumentRef.builder()
                .kbId(document.getKbId())
                .docId(document.getId())
                .docName(document.getDocName())
                .collectionName(collectionName)
                .fileType(fetch.getFileType() == null ? document.getFileType() : fetch.getFileType())
                .build();
        return ingestionKernel.ingest(ref, fetch.getContent(), spec, pgVectorStoreService, relationalChunkSink);
    }

    private String finishFailed(ScheduleStateContext context, String message) {
        context.setStatus("failed");
        context.setMessage(message);
        stateManager.finish(context);
        return "failed";
    }
}
