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

package com.zhixing.knowledge.config;

import lombok.Data;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 知识库定时摄取调度配置（rag.knowledge.schedule.*，config.md §6.8）。
 * 契约包位：knowledge/config（structure.md §3.1 包树）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag.knowledge.schedule")
public class KnowledgeScheduleProperties {

    /** 扫描间隔（毫秒） */
    private Long scanDelayMs = 10000L;

    /** 调度锁租约（秒） */
    private Integer lockSeconds = 900;

    /** 单批扫描条数 */
    private Integer batchSize = 20;

    /** 同一文档两次刷新最小间隔（秒） */
    private Integer minIntervalSeconds = 60;
}
