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

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MinerU 批量解析提交响应：批次 ID 与各文件的上传票据。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchUploadTicket {

    /** 批次 ID（轮询依据） */
    private String batchId;

    /** 各文件预签名上传 URL（与文件名顺序一致） */
    private List<String> uploadUrls;
}
