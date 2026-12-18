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

/**
 * 摄取内核契约：面向调用方（consumer/调度）的单文档摄取入口。
 */
public interface IngestionKernel {

    /**
     * 执行单文档摄取全链，返回五段计时与分块计数。
     */
    IngestionOutcome ingest(DocumentRef ref, byte[] content, IngestionSpec spec,
                            com.zhixing.core.ingest.sink.ChunkIndexWriter indexWriter,
                            com.zhixing.core.ingest.sink.ChunkSink sink);
}
