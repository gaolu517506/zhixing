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

package com.zhixing.core.chunk;

import java.util.List;

import com.zhixing.core.chunk.blockaware.ChunkContext;
import com.zhixing.core.chunk.model.ChunkBudget;
import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.parser.MarkdownDocumentParser;
import com.zhixing.core.parser.CsvDocumentParser;
import com.zhixing.core.parser.model.AssetRef;
import com.zhixing.core.parser.model.CodeBlock;
import com.zhixing.core.parser.model.HtmlTableBlock;
import com.zhixing.core.parser.model.ImageBlock;
import com.zhixing.core.parser.model.ParsedDocument;
import com.zhixing.core.parser.model.ParagraphBlock;
import com.zhixing.core.parser.model.TableBlock;
import com.zhixing.core.parser.registry.ParseProfile;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 分块夹具矩阵：九种块类型的分块行为（预算切分/整块保留/标题聚拢/图片图文一体）
 * 与 WHOLE 哨兵档、超预算切分、未知块类型分发兜底。
 */
class ChunkingFixtureTest {

    private final com.zhixing.core.chunk.blockaware.HeadingHandler sharedHeadingHandler =
            new com.zhixing.core.chunk.blockaware.HeadingHandler();

    private final ChunkingService chunkingService = new ChunkingService(
            new com.zhixing.core.chunk.blockaware.BlockAwareChunkerDispatcher(List.of(
                    new com.zhixing.core.chunk.blockaware.HeadingChunker(sharedHeadingHandler),
                    new com.zhixing.core.chunk.blockaware.ParagraphChunker(new com.zhixing.core.chunk.blockaware.ChunkPacker(new com.zhixing.core.chunk.text.TextSplitter())),
                    new com.zhixing.core.chunk.blockaware.ListChunker(new com.zhixing.core.chunk.blockaware.ChunkPacker(new com.zhixing.core.chunk.text.TextSplitter())),
                    new com.zhixing.core.chunk.blockaware.CodeChunker(),
                    new com.zhixing.core.chunk.blockaware.TableChunker(new com.zhixing.core.chunk.blockaware.ChunkPacker(new com.zhixing.core.chunk.text.TextSplitter())),
                    new com.zhixing.core.chunk.blockaware.HtmlTableChunker(new com.zhixing.core.chunk.blockaware.ChunkPacker(new com.zhixing.core.chunk.text.TextSplitter())),
                    new com.zhixing.core.chunk.blockaware.ImageChunker())),
            new com.zhixing.core.chunk.model.ChunkAssembler(),
            sharedHeadingHandler);

    private ChunkContext context(ChunkBudget budget) {
        return ChunkContext.builder()
                .budget(ChunkBudget.orDefault(budget))
                .kbId("kb-1").docId("doc-1").docName("夹具.md").collectionName("col-a")
                .build();
    }

    @Test
    @DisplayName("Markdown 解析 + 分块：标题路径注入 + 段落成块")
    void markdownHeadingPathAndParagraphs() {
        String md = "# 安装指南\n\n第一步内容。\n\n## 环境要求\n\nJDK 17 必装。";
        ParsedDocument document = new MarkdownDocumentParser().parse("a.md", md.getBytes());
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(null), ParseProfile.STANDARD);

        assertThat(drafts).hasSize(2);
        assertThat(drafts.get(0).getContent()).contains("第一步内容");
        assertThat(drafts.get(0).getMetadata().getHeadingPath()).isEqualTo("安装指南");
        assertThat(drafts.get(1).getContent()).contains("JDK 17");
        assertThat(drafts.get(1).getMetadata().getHeadingPath()).isEqualTo("安装指南 / 环境要求");
        assertThat(drafts.get(0).getMetadata().getChunkIndex()).isZero();
        assertThat(drafts.get(1).getMetadata().getChunkIndex()).isEqualTo(1);
    }

    @Test
    @DisplayName("代码块：整块保留不切分，语言标识并入块首")
    void codeBlockKeptWhole() {
        ParsedDocument document = ParsedDocument.builder().docName("a.md").fileType("md")
                .blocks(List.of(new CodeBlock(null, "java", "public class A {}")))
                .assets(List.of()).build();
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(
                ChunkBudget.builder().maxChars(5).overlap(0).build()), ParseProfile.STANDARD);
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getContent()).startsWith("java").contains("public class A {}");
    }

    @Test
    @DisplayName("HTML 表格：原样整块保留")
    void htmlTableKeptWhole() {
        String html = "<table><tr><td rowspan=\"2\">跨行</td></tr></table>";
        ParsedDocument document = ParsedDocument.builder().docName("a.md").fileType("md")
                .blocks(List.of(new HtmlTableBlock(null, html))).assets(List.of()).build();
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(
                ChunkBudget.builder().maxChars(5).overlap(0).build()), ParseProfile.STANDARD);
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getContent()).isEqualTo(html);
    }

    @Test
    @DisplayName("表格：嵌入文本附章节与表头摘要")
    void tableEmbeddingTextEnriched() {
        ParsedDocument document = new MarkdownDocumentParser().parse("a.md",
                "# 制度\n\n| 列A | 列B |\n|---|---|\n| 1 | 2 |\n".getBytes());
        System.out.println("ST3T blocks=" + document.getBlocks().stream()
                .map(b -> b.getType() + ":" + b.getClass().getSimpleName()).toList());
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(null), ParseProfile.STANDARD);
        System.out.println("ST3T embedding=" + drafts.get(0).getEmbeddingText());
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getEmbeddingText()).contains("制度").contains("表头: 列A | 列B");
        assertThat(drafts.get(0).getContent()).contains("1 | 2");
    }

    @Test
    @DisplayName("图片块：alt + 原样 Markdown 引用产出")
    void imageBlockWithReference() {
        AssetRef asset = AssetRef.builder().sourceUrl("http://img/1.png").build();
        ParsedDocument document = ParsedDocument.builder().docName("a.md").fileType("md")
                .blocks(List.of(new ImageBlock(null, "架构图", asset))).assets(List.of(asset)).build();
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(null), ParseProfile.STANDARD);
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getContent()).contains("架构图").contains("![架构图](http://img/1.png)");
    }

    @Test
    @DisplayName("超预算段落：句读边界切分 + 相邻重叠")
    void longParagraphSplitWithOverlap() {
        String longText = "这是第一句话。这是第二句话。这是第三句话。这是第四句话。这是第五句话。";
        ParsedDocument document = ParsedDocument.builder().docName("a.md").fileType("md")
                .blocks(List.of(new ParagraphBlock(null, longText))).assets(List.of()).build();
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(
                ChunkBudget.builder().maxChars(20).overlap(5).build()), ParseProfile.STANDARD);
        assertThat(drafts.size()).isGreaterThanOrEqualTo(2);
        assertThat(drafts.get(0).getContent()).hasSizeLessThanOrEqualTo(20);
    }

    @Test
    @DisplayName("WHOLE 哨兵档：整文档单块不分块")
    void wholeProfileSingleChunk() {
        ParsedDocument document = new MarkdownDocumentParser().parse("a.md",
                "# A\n\n内容一。\n\n# B\n\n内容二。".getBytes());
        List<ChunkDraft> drafts = chunkingService.chunk(document, context(null), ParseProfile.WHOLE);
        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).getContent()).contains("内容一").contains("内容二");
        assertThat(drafts.get(0).getMetadata().getChunkIndex()).isZero();
    }

    @Test
    @DisplayName("未知块类型分发抛异常不静默丢块")
    void unknownBlockTypeThrows() {
        ParsedDocument document = ParsedDocument.builder().docName("a.md").fileType("md")
                .blocks(List.of(new ParagraphBlock(null, "x") {
                })).assets(List.of()).build();
        document.getBlocks().get(0).setType(null);
        assertThatThrownBy(() -> chunkingService.chunk(document, context(null), ParseProfile.STANDARD))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("CSV 解析：首行表头 + 数据行成 TableBlock")
    void csvParsedAsTable() {
        ParsedDocument document = new CsvDocumentParser().parse("a.csv", "名称,数量\n笔,5\n".getBytes());
        assertThat(document.getBlocks()).hasSize(1);
        TableBlock table = (TableBlock) document.getBlocks().get(0);
        assertThat(table.getHeader()).containsExactly("名称", "数量");
        assertThat(table.getRows().get(0)).containsExactly("笔", "5");
    }
}
