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

package com.zhixing.rag.core.vector;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 向量空间标识（任务创建入参 vectorSpaceId{logicalName, namespace}）：
 * logicalName 指向逻辑知识库集合，namespace 为可选隔离后缀。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VectorSpaceId {

    /** 逻辑名（知识库集合名） */
    private String logicalName;

    /** 命名空间（可空） */
    private String namespace;
}
