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

package com.zhixing.knowledge.mq.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 知识文档分块事件（事务消息载荷）：consumer 依此执行摄取全链；
 * fileBytes 为 base64 文件字节（chunk 模式直传，对象存储集成后演进为引用传递）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeDocumentChunkEvent implements Serializable {

    /** 文档 ID */
    private String docId;

    /** 知识库 ID */
    private String kbId;

    /** Collection 名称 */
    private String collectionName;

    /** 文档名 */
    private String docName;

    /** 文件类型（小写扩展名） */
    private String fileType;

    /** 文件字节（base64） */
    private String fileBytes;

    /** 摄取配置 JSON */
    private String ingestionSpec;

    /** 操作人 */
    private String operatorId;
}
