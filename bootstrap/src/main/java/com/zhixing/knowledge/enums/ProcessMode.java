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

package com.zhixing.knowledge.enums;

/**
 * 文档处理模式（t_knowledge_document.process_mode）：
 * chunk = 直连分块链路（本票）；pipeline = 流水线编排（后续票）。
 */
public enum ProcessMode {

    /** 直连分块链路 */
    CHUNK,

    /** 流水线编排 */
    PIPELINE
}
