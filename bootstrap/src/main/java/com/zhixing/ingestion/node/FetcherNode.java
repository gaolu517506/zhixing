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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.ingestion.domain.context.DocumentSource;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.enums.SourceType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.strategy.fetcher.DocumentFetcher;
import com.zhixing.ingestion.strategy.fetcher.FetchResult;

import cn.hutool.crypto.digest.DigestUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * Fetcher 节点：按来源类型抓取文档内容进上下文（FILE 取已上传字节或本地路径；
 * URL/FEISHU 走抓取器链，112 支持条件刷新元信息透传）。
 */
@Component
@RequiredArgsConstructor
public class FetcherNode extends IngestionNode {

    private final List<DocumentFetcher> fetchers;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.FETCHER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        DocumentSource source = context.getSource();
        if (source == null || source.getType() == null) {
            throw new IllegalStateException("任务缺少文档源（source）");
        }
        if (source.getType() == SourceType.FILE) {
            byte[] bytes = context.getDocument().getRawBytes();
            if (bytes == null) {
                try {
                    bytes = Files.readAllBytes(Path.of(source.getLocation()));
                } catch (Exception ex) {
                    throw new IllegalStateException("本地文件读取失败: " + source.getLocation(), ex);
                }
                context.getDocument().setRawBytes(bytes);
            }
            ensureFileName(context, source);
            return output(context.getDocument().getFileName(), context.getDocument().getFileType(), bytes.length,
                    null, null, DigestUtil.sha256Hex(bytes));
        }
        DocumentFetcher fetcher = fetchers.stream()
                .filter(candidate -> candidate.supports(source.getType()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("不支持的来源类型: " + source.getType()));
        FetchResult result = fetcher.fetchConditional(source,
                asString(context.getMetadata().get("etag")),
                asString(context.getMetadata().get("lastModified")));
        if (Boolean.TRUE.equals(result.getNotModified())) {
            context.getMetadata().put("notModified", true);
            return output(result.getFileName(), result.getFileType(), 0,
                    result.getEtag(), result.getLastModified(), result.getContentHash());
        }
        context.getDocument().setRawBytes(result.getContent());
        context.getDocument().setFileName(result.getFileName());
        context.getDocument().setFileType(result.getFileType());
        context.getMetadata().put("etag", result.getEtag());
        context.getMetadata().put("lastModified", result.getLastModified());
        context.getMetadata().put("contentHash", result.getContentHash());
        return output(result.getFileName(), result.getFileType(),
                result.getContent() == null ? 0 : result.getContent().length,
                result.getEtag(), result.getLastModified(), result.getContentHash());
    }

    private void ensureFileName(IngestionContext context, DocumentSource source) {
        if (context.getDocument().getFileName() == null || context.getDocument().getFileName().isBlank()) {
            String name = source.getFileName() != null ? source.getFileName() : source.getLocation();
            context.getDocument().setFileName(name);
            int dot = name == null ? -1 : name.lastIndexOf('.');
            context.getDocument().setFileType(dot >= 0 ? name.substring(dot + 1).toLowerCase() : "txt");
        }
    }

    private Map<String, Object> output(String fileName, String fileType, int size,
                                       String etag, String lastModified, String contentHash) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("fileName", fileName);
        output.put("fileType", fileType);
        output.put("size", size);
        output.put("etag", etag);
        output.put("lastModified", lastModified);
        output.put("contentHash", contentHash);
        return output;
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
