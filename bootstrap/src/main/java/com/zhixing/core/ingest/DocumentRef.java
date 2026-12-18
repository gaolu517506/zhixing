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

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 摄取目标定位：文档归属（kb/collection）与来源文件描述。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentRef {

    /** 知识库 ID */
    private String kbId;

    /** 文档 ID */
    private String docId;

    /** 文档名 */
    private String docName;

    /** Collection 名称（向量隔离单位） */
    private String collectionName;

    /** 文件类型（小写扩展名） */
    private String fileType;
}
