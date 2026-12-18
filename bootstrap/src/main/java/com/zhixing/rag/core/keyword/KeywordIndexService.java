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

package com.zhixing.rag.core.keyword;

import java.util.List;

import com.zhixing.core.chunk.model.Chunk;

/**
 * 关键词索引写入契约：全库共享索引按 collection_name 字段区分知识库
 * （rag.keyword.type=es 时由 EsKeywordIndexService 实现）。
 */
public interface KeywordIndexService {

    int index(List<Chunk> chunks);

    void deleteByDocument(String collectionName, String docId);

    void deleteByCollection(String collectionName);
}
