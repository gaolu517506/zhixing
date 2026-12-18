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

package com.zhixing.ingestion.domain.context;

import java.util.Map;

import com.zhixing.ingestion.domain.enums.SourceType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文档源描述（任务创建入参/上下文载荷）：来源类型 + 定位 + 凭证。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentSource {

    /** 来源类型：file/url/feishu */
    private SourceType type;

    /** 路径/URL/资源标识 */
    private String location;

    /** 文件名（可空，缺省从 location 推导） */
    private String fileName;

    /** 凭证（API Token、账密等） */
    private Map<String, String> credentials;
}
