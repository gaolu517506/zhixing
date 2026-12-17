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

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * MinerU SaaS 解析配置（mineru.* 顶层段）。
 */
@Data
@ConfigurationProperties(prefix = "mineru")
public class MinerUProperties {

    /** SaaS API 基址 */
    private String apiUrl = "https://mineru.net/api/v4";

    /** API Key（环境变量注入） */
    private String apiKey;

    /** 状态轮询间隔（秒） */
    private Integer pollIntervalSeconds = 5;

    /** 单文档解析超时（秒） */
    private Integer timeoutSeconds = 300;

    /** 是否启用表格识别 */
    private Boolean enableTable = true;

    /** 是否启用公式识别 */
    private Boolean enableFormula = true;

    /** 是否启用 OCR */
    private Boolean ocr = false;

    /** OCR 语言 */
    private String language = "ch";

    /** 并发解析上限 */
    private Integer concurrencyLimit = 5;

    /** 分布式信号量名 */
    private String semaphoreName = "rag:mineru:parse";

    /** 信号量最长等待（秒） */
    private Integer maxWaitSeconds = 30;

    /** 信号量租约（秒） */
    private Integer leaseSeconds = 900;
}
