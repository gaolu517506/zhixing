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

package com.zhixing.core.parser.mineru;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MinerU 单文件任务状态快照（轮询结果）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinerUTaskState {

    /** 批次 ID */
    private String batchId;

    /** 文件名 */
    private String fileName;

    /** 批次状态 */
    private MinerUStatus status;

    /** 解析结果（markdown 全文）下载 URL */
    private String resultUrl;

    /** 失败原因（失败时） */
    private String errorMessage;
}
