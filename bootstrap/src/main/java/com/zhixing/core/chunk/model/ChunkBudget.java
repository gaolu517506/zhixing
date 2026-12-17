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

package com.zhixing.core.chunk.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分块预算（ingestionSpec.chunkBudget）：块大小上限与相邻块重叠；
 * 整文档不分块以 sentinel 哨兵值表达（见 IngestionSpecSchemaProvider）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkBudget {

    /** 单块字符上限 */
    private Integer maxChars;

    /** 相邻块重叠字符数 */
    private Integer overlap;

    /**
     * 兜底默认预算（未配置时的系统默认值）。
     */
    public static ChunkBudget defaults() {
        return ChunkBudget.builder().maxChars(1000).overlap(128).build();
    }

    /**
     * 空预算回退默认（null 安全）。
     */
    public static ChunkBudget orDefault(ChunkBudget budget) {
        return budget == null ? defaults() : budget;
    }
}
