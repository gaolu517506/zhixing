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
 * MinerU 批量解析提交请求体。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BatchSubmitRequest {

    /** 是否启用表格识别 */
    private Boolean enableTable;

    /** 是否启用公式识别 */
    private Boolean enableFormula;

    /** 语言 */
    private String language;

    /** 文件名列表（与文件一一对应） */
    private List<String> fileNameList;
}
