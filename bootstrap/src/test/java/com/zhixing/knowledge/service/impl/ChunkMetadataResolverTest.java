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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.zhixing.knowledge.dao.entity.KnowledgeChunkDO;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeChunkMapper;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;

/**
 * 分块元数据解析器测试：按 chunkId 批量回表补文档信息；按 docId 批量取文档名。
 */
class ChunkMetadataResolverTest {

    private final KnowledgeChunkMapper chunkMapper = mock(KnowledgeChunkMapper.class);
    private final KnowledgeDocumentMapper documentMapper = mock(KnowledgeDocumentMapper.class);

    private final ChunkMetadataResolver resolver = new ChunkMetadataResolver(chunkMapper, documentMapper);

    @Test
    @DisplayName("resolve：命中分块批量回表，补齐 docId/chunkIndex/docName")
    void resolveEnrichesChunkMetadata() {
        KnowledgeChunkDO c1 = KnowledgeChunkDO.builder().id("chunk-1").docId("doc-1").chunkIndex(0).build();
        KnowledgeChunkDO c2 = KnowledgeChunkDO.builder().id("chunk-2").docId("doc-2").chunkIndex(3).build();
        when(chunkMapper.selectByIds(anyCollection())).thenReturn(List.of(c1, c2));
        KnowledgeDocumentDO d1 = KnowledgeDocumentDO.builder().id("doc-1").docName("文档一.md").build();
        KnowledgeDocumentDO d2 = KnowledgeDocumentDO.builder().id("doc-2").docName("文档二.md").build();
        when(documentMapper.selectByIds(anyCollection())).thenReturn(List.of(d1, d2));

        Map<String, ChunkMetadataResolver.ChunkMeta> result =
                resolver.resolve(List.of("chunk-1", "chunk-2"));

        assertThat(result).hasSize(2);
        assertThat(result.get("chunk-1").docId()).isEqualTo("doc-1");
        assertThat(result.get("chunk-1").chunkIndex()).isEqualTo(0);
        assertThat(result.get("chunk-1").docName()).isEqualTo("文档一.md");
        assertThat(result.get("chunk-2").docId()).isEqualTo("doc-2");
        assertThat(result.get("chunk-2").chunkIndex()).isEqualTo(3);
        assertThat(result.get("chunk-2").docName()).isEqualTo("文档二.md");
        verify(chunkMapper).selectByIds(anyCollection());
        verify(documentMapper).selectByIds(anyCollection());
    }

    @Test
    @DisplayName("resolve：文档行缺失时 docName 为 null，分块元数据仍返回")
    void resolveToleratesMissingDocument() {
        KnowledgeChunkDO chunk = KnowledgeChunkDO.builder().id("chunk-9").docId("doc-x").chunkIndex(1).build();
        when(chunkMapper.selectByIds(anyCollection())).thenReturn(List.of(chunk));
        when(documentMapper.selectByIds(anyCollection())).thenReturn(List.of());

        Map<String, ChunkMetadataResolver.ChunkMeta> result = resolver.resolve(List.of("chunk-9"));

        assertThat(result).hasSize(1);
        assertThat(result.get("chunk-9").docId()).isEqualTo("doc-x");
        assertThat(result.get("chunk-9").docName()).isNull();
    }

    @Test
    @DisplayName("resolveDocNames：按 docId 批量取文档名；空集合零回表")
    void resolveDocNamesBatchLoads() {
        KnowledgeDocumentDO doc = KnowledgeDocumentDO.builder().id("doc-1").docName("文档一.md").build();
        when(documentMapper.selectByIds(anyCollection())).thenReturn(List.of(doc));

        Map<String, String> result = resolver.resolveDocNames(List.of("doc-1", " "));

        assertThat(result).containsOnlyKeys("doc-1");
        assertThat(result.get("doc-1")).isEqualTo("文档一.md");

        assertThat(resolver.resolveDocNames(List.of())).isEmpty();
        assertThat(resolver.resolve(List.of())).isEmpty();
        // 空集合不触发额外回表：documentMapper 仅被上面的批量调用命中一次
        verify(documentMapper).selectByIds(anyCollection());
        verifyNoInteractions(chunkMapper);
    }
}
