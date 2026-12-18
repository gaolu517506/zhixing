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

package com.zhixing.ingestion.domain.settings;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Chunker 节点配置（附录 D：strategy=fixed_size + chunkSize=512 + overlapSize=128）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChunkerSettings {

    /** 分块策略（fixed_size 固定窗口） */
    private String strategy;

    /** 单块大小（字符） */
    private Integer chunkSize;

    /** 相邻块重叠（字符） */
    private Integer overlapSize;
}
