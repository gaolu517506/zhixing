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

package com.zhixing.knowledge.support;

import com.zhixing.core.ingest.VectorTarget;

/**
 * 向量写入目标解析器：知识库 → collection（当前取知识库表 collection_name，
 * 全局默认集合回退 rag.default.collection-name 语义在调用方处理）。
 */
@FunctionalInterface
public interface VectorTargetResolver {

    /**
     * 按知识库解析向量写入目标。
     */
    VectorTarget resolve(String kbId, String collectionName);
}
