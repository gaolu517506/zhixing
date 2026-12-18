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

package com.zhixing.ingestion.node;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.framework.distributedid.CustomIdentifierGenerator;
import com.zhixing.infra.embedding.EmbeddingService;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.settings.IndexerSettings;
import com.zhixing.rag.core.vector.PgVectorStoreService;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Indexer 节点：分块经真实嵌入（infra-ai EmbeddingService，batch）写入 pgvector
 * （默认 collection 取 rag.default.collection-name）；includeEnhancedContent 语义
 * 由 chunker 输入文本承载（enhancedText 优先），metadataFields 记录于节点输出。
 */
@Component
@RequiredArgsConstructor
public class IndexerNode extends IngestionNode {

    private final EmbeddingService embeddingService;
    private final PgVectorStoreService pgVectorStoreService;
    private final CustomIdentifierGenerator identifierGenerator;

    @Value("${rag.default.collection-name:zhixing_default_store}")
    private String defaultCollectionName;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.INDEXER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        IndexerSettings settings = bindSettings(config);
        List<ChunkDraft> drafts = context.getChunks();
        if (drafts == null || drafts.isEmpty()) {
            throw new IllegalStateException("Indexer 节点缺少输入分块（请先经 Chunker 节点切分）");
        }
        List<String> texts = drafts.stream().map(ChunkDraft::textForEmbedding).toList();
        List<float[]> embeddings = embeddingService.embedBatch(texts);

        List<Chunk> chunks = new ArrayList<>();
        List<EmbeddedChunk> embeddedChunks = new ArrayList<>();
        for (int i = 0; i < drafts.size(); i++) {
            ChunkDraft draft = drafts.get(i);
            draft.setMetadata(ChunkMetadata.builder()
                    .docId(context.getTaskId())
                    .docName(context.getDocument().getFileName())
                    .chunkIndex(i)
                    .collectionName(defaultCollectionName)
                    .build());
            chunks.add(Chunk.fromDraft(identifierGenerator.nextUUID(draft), draft));
            embeddedChunks.add(EmbeddedChunk.builder()
                    .draft(draft)
                    .embedding(embeddings.get(i))
                    .build());
        }
        if (!chunks.isEmpty()) {
            pgVectorStoreService.deleteByDocument(chunks.get(0).getMetadata());
        }
        int indexed = pgVectorStoreService.index(chunks, embeddedChunks);
        context.setIndexedCount(indexed);

        Map<String, Object> output = new LinkedHashMap<>();
        output.put("indexed", indexed);
        output.put("dimension", embeddingService.dimension());
        output.put("embeddingModel", settings.getEmbeddingModel());
        output.put("includeEnhancedContent", settings.getIncludeEnhancedContent());
        output.put("metadataFields", settings.getMetadataFields());
        output.put("collectionName", defaultCollectionName);
        return output;
    }

    private IndexerSettings bindSettings(NodeConfig config) {
        Map<String, Object> settings = config.getSettings();
        if (settings == null || settings.isEmpty()) {
            return IndexerSettings.builder().build();
        }
        return JSONUtil.toBean(JSONUtil.toJsonStr(settings), IndexerSettings.class);
    }
}
