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

import com.zhixing.ingestion.domain.context.DocumentSource;
import com.zhixing.ingestion.domain.enums.SourceType;

/**
 * 文档抓取器契约：按来源类型（file/url/feishu）抓取文档内容；
 * 支持条件刷新（If-None-Match/If-Modified-Since）用于定时刷新 etag 短路。
 */
public interface DocumentFetcher {

    /**
     * 是否支持该来源类型。
     */
    boolean supports(SourceType sourceType);

    /**
     * 抓取文档内容。
     */
    FetchResult fetch(DocumentSource source);

    /**
     * 条件抓取（增量刷新）：带上次 etag/lastModified 发起条件请求，
     * 命中 304 时返回 notModified=true 的短路结果；默认退化为普通抓取。
     */
    default FetchResult fetchConditional(DocumentSource source, String lastEtag, String lastModified) {
        return fetch(source);
    }
}
