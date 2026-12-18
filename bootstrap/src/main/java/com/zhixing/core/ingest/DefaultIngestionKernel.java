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

package com.zhixing.core.ingest;

import java.util.List;

import com.zhixing.core.chunk.ChunkingService;
import com.zhixing.core.chunk.model.Chunk;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.EmbeddedChunk;
import com.zhixing.core.chunk.blockaware.ChunkContext;
import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.ingest.embed.ChunkEmbeddingService;
import com.zhixing.core.ingest.sink.ChunkIndexWriter;
import com.zhixing.core.ingest.sink.ChunkSink;
import com.zhixing.core.parser.registry.ParseProfile;
import com.zhixing.core.parser.registry.ParserRegistry;
import com.zhixing.framework.distributedid.CustomIdentifierGenerator;

import org.springframework.stereotype.Component;

/**
 * 默认摄取内核：解析（extract）→ 分块（chunk）→ 嵌入（embed）→ 持久化（persist）
 * 的单文档全链编排，产出五段计时供分块日志表落库。
 */
@Component
public class DefaultIngestionKernel implements IngestionKernel {

    private final ParserRegistry parserRegistry;
    private final ChunkingService chunkingService;
    private final ChunkEmbeddingService chunkEmbeddingService;
    private final CustomIdentifierGenerator identifierGenerator;

    public DefaultIngestionKernel(ParserRegistry parserRegistry, ChunkingService chunkingService,
                                  ChunkEmbeddingService chunkEmbeddingService,
                                  CustomIdentifierGenerator identifierGenerator) {
        this.parserRegistry = parserRegistry;
        this.chunkingService = chunkingService;
        this.chunkEmbeddingService = chunkEmbeddingService;
        this.identifierGenerator = identifierGenerator;
    }

    /**
     * 单文档摄取全链。
     *
     * @param ref         文档定位
     * @param content     原始字节
     * @param spec        摄取配置
     * @param indexWriter 向量索引写入端
     * @param sink        关系分块落库端
     * @return 五段计时与分块计数；失败时 errorMessage 在场
     */
    public IngestionOutcome ingest(DocumentRef ref, byte[] content, IngestionSpec spec,
                                   ChunkIndexWriter indexWriter, ChunkSink sink) {
        long start = System.currentTimeMillis();
        try {
            long t0 = System.currentTimeMillis();
            ParseProfile profile = ParseProfile.valueOf(spec.getParseProfile().toUpperCase());
            com.zhixing.core.parser.model.ParsedDocument document =
                    parserRegistry.parse(ref.getDocName(), ref.getFileType(), content);
            long t1 = System.currentTimeMillis();

            ChunkContext chunkContext = ChunkContext.builder()
                    .budget(ChunkBudget.orDefault(spec.getChunkBudget()))
                    .kbId(ref.getKbId())
                    .docId(ref.getDocId())
                    .docName(ref.getDocName())
                    .collectionName(ref.getCollectionName())
                    .build();
            List<ChunkDraft> drafts = chunkingService.chunk(document, chunkContext, profile);
            long t2 = System.currentTimeMillis();

            List<Chunk> chunks = drafts.stream()
                    .map(draft -> Chunk.fromDraft(identifierGenerator.nextUUID(draft), draft))
                    .toList();
            List<EmbeddedChunk> embedded = chunkEmbeddingService.embed(drafts, ref.getCollectionName());
            long t3 = System.currentTimeMillis();

            indexWriter.deleteByDocument(chunkContext.metadata(0));
            int indexed = indexWriter.index(chunks, embedded);
            int persisted = sink.write(chunks);
            long t4 = System.currentTimeMillis();

            return IngestionOutcome.builder()
                    .extractDuration(t1 - t0)
                    .chunkDuration(t2 - t1)
                    .embedDuration(t3 - t2)
                    .persistDuration(t4 - t3)
                    .totalDuration(System.currentTimeMillis() - start)
                    .chunkCount(persisted)
                    .build();
        } catch (Exception ex) {
            return IngestionOutcome.failed(ex.getMessage());
        }
    }
}
