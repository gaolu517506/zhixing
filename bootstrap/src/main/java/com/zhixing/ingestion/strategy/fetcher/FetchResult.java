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

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 抓取结果：内容字节 + 文件名/类型 + 增量刷新元信息（etag/lastModified/contentHash）
 * 与 304 短路标记。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FetchResult {

    /** 内容字节（304 短路时为空） */
    private byte[] content;

    /** 文件名 */
    private String fileName;

    /** 文件类型（小写扩展名，如 pdf/md/txt） */
    private String fileType;

    /** ETag 响应头 */
    private String etag;

    /** Last-Modified 响应头 */
    private String lastModified;

    /** 内容哈希（sha256 hex） */
    private String contentHash;

    /** 是否命中 304 未修改（条件请求短路） */
    private Boolean notModified;
}
