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
 * 摄取执行产物：五段计时（extract/chunk/embed/persist/total，毫秒）与分块计数/错误。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IngestionOutcome {

    /** 提取（解析）耗时 ms */
    private Long extractDuration;

    /** 分块耗时 ms */
    private Long chunkDuration;

    /** 向量化耗时 ms */
    private Long embedDuration;

    /** DB 持久化耗时 ms */
    private Long persistDuration;

    /** 总耗时 ms */
    private Long totalDuration;

    /** 分块数量 */
    private Integer chunkCount;

    /** 错误信息（失败时） */
    private String errorMessage;

    /**
     * 空产物（失败初始态）。
     */
    public static IngestionOutcome failed(String message) {
        return IngestionOutcome.builder().errorMessage(message).chunkCount(0).build();
    }
}
