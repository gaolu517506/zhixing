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

package com.zhixing.knowledge.mq;

import java.util.Base64;

import com.zhixing.core.ingest.DocumentRef;
import com.zhixing.core.ingest.IngestionKernel;
import com.zhixing.core.ingest.IngestionOutcome;
import com.zhixing.core.ingest.IngestionSpec;
import com.zhixing.framework.idempotent.IdempotentConsume;
import com.zhixing.framework.mq.MessageWrapper;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentChunkLogDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentChunkLogMapper;
import com.zhixing.knowledge.mq.event.KnowledgeDocumentChunkEvent;
import com.zhixing.knowledge.service.KnowledgeDocumentService;
import com.zhixing.knowledge.support.IngestionSpecCodec;
import com.zhixing.knowledge.sink.RelationalChunkSink;
import com.zhixing.rag.core.vector.PgVectorStoreService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 知识文档分块消费者：事务消息投递后执行摄取全链
 * （状态 RUNNING → 解析/分块/嵌入/写库 → SUCCESS/FAILED），
 * 经 @IdempotentConsume（Redis SET NX + uuid）实现幂等消费；
 * 分块结果走 RelationalChunkSink（关系表）与 PgVectorStoreService（向量表）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@RocketMQMessageListener(topic = KnowledgeDocumentChunkConsumer.CHUNK_TOPIC,
        consumerGroup = "zhixing-knowledge-doc-chunk-consumer")
public class KnowledgeDocumentChunkConsumer implements RocketMQListener<MessageWrapper> {

    /** 分块事务消息 topic（与生产端一致） */
    public static final String CHUNK_TOPIC = "zhixing-knowledge-doc-chunk-topic";

    private final KnowledgeDocumentService documentService;
    private final IngestionKernel ingestionKernel;
    private final RelationalChunkSink relationalChunkSink;
    private final PgVectorStoreService pgVectorStoreService;
    private final KnowledgeDocumentChunkLogMapper chunkLogMapper;

    @Override
    @IdempotentConsume(keyPrefix = "doc-chunk:", key = "#message.keys", keyTimeout = 3600L)
    @SuppressWarnings("unchecked")
    public void onMessage(MessageWrapper message) {
        // framework-api §8.4：真实链路 body 为 JSON 泛型对象（Map），按字段二次反序列化为事件
        Object rawBody = message.getBody();
        log.info("分块消息 body 类型={} 摘要={}", rawBody == null ? "null" : rawBody.getClass().getSimpleName(),
                rawBody == null ? "null" : rawBody.toString().substring(0, Math.min(120, rawBody.toString().length())));
        KnowledgeDocumentChunkEvent event;
        if (rawBody instanceof KnowledgeDocumentChunkEvent typed) {
            event = typed;
        } else {
            event = cn.hutool.json.JSONUtil.toBean(cn.hutool.json.JSONUtil.toJsonStr(rawBody),
                    KnowledgeDocumentChunkEvent.class);
        }
        log.info("分块消息消费开始 docId={} uuid={}", event.getDocId(), message.getUuid());
        documentService.markRunning(event.getDocId());

        IngestionSpec spec = IngestionSpecCodec.decode(event.getIngestionSpec());
        if (spec == null) {
            spec = IngestionSpec.builder()
                    .parseProfile("STANDARD")
                    .chunkBudget(com.zhixing.core.chunk.model.ChunkBudget.defaults())
                    .build();
        } else if (spec.getParseProfile() == null) {
            spec.setParseProfile("STANDARD");
        }

        long start = System.currentTimeMillis();
        IngestionOutcome outcome = ingestionKernel.ingest(
                DocumentRef.builder()
                        .kbId(event.getKbId())
                        .docId(event.getDocId())
                        .docName(event.getDocName())
                        .collectionName(event.getCollectionName())
                        .fileType(event.getFileType())
                        .build(),
                Base64.getDecoder().decode(event.getFileBytes()),
                spec,
                pgVectorStoreService,
                relationalChunkSink);

        persistChunkLog(event, spec, outcome, start);
        if (outcome.getErrorMessage() != null) {
            documentService.markFailed(event.getDocId(), outcome.getErrorMessage());
            log.info("分块消息消费失败 docId={} 原因: {}", event.getDocId(), outcome.getErrorMessage());
            return;
        }
        documentService.markSuccess(event.getDocId(), outcome.getChunkCount());
        log.info("分块消息消费完成 docId={} chunkCount={} 总耗时={}ms",
                event.getDocId(), outcome.getChunkCount(), outcome.getTotalDuration());
    }

    private void persistChunkLog(KnowledgeDocumentChunkEvent event, IngestionSpec spec,
                                 IngestionOutcome outcome, long start) {
        KnowledgeDocumentChunkLogDO chunkLog = KnowledgeDocumentChunkLogDO.builder()
                .docId(event.getDocId())
                .status(outcome.getErrorMessage() == null ? "success" : "failed")
                .processMode("chunk")
                .parseProfile(spec.getParseProfile().toLowerCase())
                .extractDuration(outcome.getExtractDuration())
                .chunkDuration(outcome.getChunkDuration())
                .embedDuration(outcome.getEmbedDuration())
                .persistDuration(outcome.getPersistDuration())
                .totalDuration(outcome.getTotalDuration())
                .chunkCount(outcome.getChunkCount())
                .errorMessage(outcome.getErrorMessage())
                .startTime(new java.util.Date(start))
                .endTime(new java.util.Date())
                .build();
        chunkLogMapper.insert(chunkLog);
    }
}
