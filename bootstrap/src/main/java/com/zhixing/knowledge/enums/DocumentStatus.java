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
 * 文档分块状态（t_knowledge_document.status）。
 */
public enum DocumentStatus {

    /** 待处理（上传完成未分块） */
    PENDING,

    /** 分块进行中（MQ 消费执行） */
    RUNNING,

    /** 分块完成 */
    SUCCESS,

    /** 分块失败 */
    FAILED
}
