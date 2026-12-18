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
import com.zhixing.knowledge.sink.RelationalChunkSink;
import com.zhixing.knowledge.support.IngestionSpecCodec;
import com.zhixing.rag.config.RagStorageProperties;
import com.zhixing.rag.core.storage.ObjectStorageClient;
import com.zhixing.rag.core.vector.PgVectorStoreService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

/**
 * 知识文档分块消费者：从对象存储（kb-bucket）按 event.fileKey 读取原文件字节执行摄取全链
 * （ST-6 裁决引用形态，不再走 base64）；状态 RUNNING → SUCCESS/FAILED + 分块日志落库；
 * 经 @IdempotentConsume（keys=docId）幂等消费。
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
    private final ObjectStorageClient objectStorageClient;
    private final RagStorageProperties storageProperties;

    @Override
    @IdempotentConsume(keyPrefix = "doc-chunk:", key = "#message.uuid", keyTimeout = 3600L)
    public void onMessage(MessageWrapper message) {
        // framework-api §8.4：真实链路 body 为 JSON 泛型对象（Map），按字段二次反序列化为事件
        Object rawBody = message.getBody();
        KnowledgeDocumentChunkEvent event;
        if (rawBody instanceof KnowledgeDocumentChunkEvent typed) {
            event = typed;
        } else {
            event = cn.hutool.json.JSONUtil.toBean(cn.hutool.json.JSONUtil.toJsonStr(rawBody),
                    KnowledgeDocumentChunkEvent.class);
        }
        log.info("分块消息消费开始 docId={} fileKey={} uuid={}", event.getDocId(), event.getFileKey(),
                message.getUuid());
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
        byte[] content = loadContent(event);
        IngestionOutcome outcome = ingestionKernel.ingest(
                DocumentRef.builder()
                        .kbId(event.getKbId())
                        .docId(event.getDocId())
                        .docName(event.getDocName())
                        .collectionName(event.getCollectionName())
                        .fileType(event.getFileType())
                        .build(),
                content,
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
        log.info("分块消息消费完成 docId={} chunkCount={} 总耗时={}ms", event.getDocId(),
                outcome.getChunkCount(), outcome.getTotalDuration());
    }

    private byte[] loadContent(KnowledgeDocumentChunkEvent event) {
        if (event.getFileKey() == null || event.getFileKey().isBlank()) {
            throw new IllegalStateException("分块事件缺少 fileKey（对象存储引用）: docId=" + event.getDocId());
        }
        return objectStorageClient.getObject(storageProperties.getKbBucket(), event.getFileKey());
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
