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
 * 文档级摄取配置（t_knowledge_document.ingestion_spec 的结构化形态）：
 * 解析档位 + 分块预算；JSON 编解码经 IngestionSpecCodec 单点完成。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionSpec {

    /** 解析档位（standard/advanced/ocr/whole） */
    private String parseProfile;

    /** 分块预算 */
    private com.zhixing.core.chunk.model.ChunkBudget chunkBudget;
}
