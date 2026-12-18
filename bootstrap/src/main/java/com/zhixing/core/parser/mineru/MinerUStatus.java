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

/**
 * MinerU 批次状态枚举（SaaS 侧状态语义）。
 */
public enum MinerUStatus {

    /** 已提交待处理 */
    PENDING,

    /** 解析进行中 */
    RUNNING,

    /** 解析完成 */
    DONE,

    /** 解析失败 */
    FAILED,

    /** 未知状态（SaaS 返回未识别枚举值的兜底） */
    UNKNOWN;

    /**
     * 解析 SaaS 状态串；大小写不敏感，未识别回落 UNKNOWN。
     */
    public static MinerUStatus of(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toUpperCase()) {
            case "PENDING", "WAITING" -> PENDING;
            case "RUNNING", "PROCESSING" -> RUNNING;
            case "DONE", "COMPLETED", "SUCCESS" -> DONE;
            case "FAILED", "ERROR" -> FAILED;
            default -> UNKNOWN;
        };
    }
}
