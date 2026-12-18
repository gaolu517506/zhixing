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

package com.zhixing.ingestion.strategy.fetcher;

import java.util.LinkedHashMap;
import java.util.Map;

import com.zhixing.ingestion.domain.context.DocumentSource;
import com.zhixing.ingestion.domain.enums.SourceType;
import com.zhixing.ingestion.util.HttpClientHelper;

import cn.hutool.crypto.digest.DigestUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * HTTP URL 抓取器：GET 抓取远程文档；条件抓取带 If-None-Match/If-Modified-Since，
 * 304 命中时返回 notModified 短路结果（定时刷新 etag 比对基础）。
 */
@Component
@RequiredArgsConstructor
public class HttpUrlFetcher implements DocumentFetcher {

    private final HttpClientHelper httpClientHelper;

    @Override
    public boolean supports(SourceType sourceType) {
        return sourceType == SourceType.URL;
    }

    @Override
    public FetchResult fetch(DocumentSource source) {
        return fetchConditional(source, null, null);
    }

    @Override
    public FetchResult fetchConditional(DocumentSource source, String lastEtag, String lastModified) {
        Map<String, String> headers = new LinkedHashMap<>();
        if (lastEtag != null && !lastEtag.isBlank()) {
            headers.put("If-None-Match", lastEtag);
        }
        if (lastModified != null && !lastModified.isBlank()) {
            headers.put("If-Modified-Since", lastModified);
        }
        HttpClientHelper.HttpFetchResponse response = httpClientHelper.get(source.getLocation(), headers);
        if (response.notModified()) {
            return FetchResult.builder()
                    .notModified(true)
                    .etag(lastEtag)
                    .lastModified(lastModified)
                    .fileName(fileNameOf(source))
                    .fileType(fileTypeOf(source.getLocation(), response.contentType()))
                    .build();
        }
        if (!response.ok()) {
            throw new IllegalStateException("URL 抓取失败: HTTP " + response.statusCode() + " - " + source.getLocation());
        }
        byte[] body = response.body();
        return FetchResult.builder()
                .notModified(false)
                .content(body)
                .contentHash(DigestUtil.sha256Hex(body))
                .etag(response.etag())
                .lastModified(response.lastModified())
                .fileName(fileNameOf(source))
                .fileType(fileTypeOf(source.getLocation(), response.contentType()))
                .build();
    }

    private String fileNameOf(DocumentSource source) {
        if (source.getFileName() != null && !source.getFileName().isBlank()) {
            return source.getFileName();
        }
        String path = source.getLocation();
        int slash = path.lastIndexOf('/');
        String name = slash >= 0 ? path.substring(slash + 1) : path;
        return name.contains("?") ? name.substring(0, name.indexOf('?')) : name;
    }

    private String fileTypeOf(String url, String contentType) {
        String fileName = url.contains("?") ? url.substring(0, url.indexOf('?')) : url;
        if (fileName.contains(".")) {
            return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        }
        if (contentType != null && contentType.contains("markdown")) {
            return "md";
        }
        return "txt";
    }
}
