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

package com.zhixing.ingestion.domain.enums;

/**
 * 摄取任务/节点状态（契约序列化小写字符串：pending/running/success/failed）。
 */
public enum IngestionStatus {

    PENDING,
    RUNNING,
    SUCCESS,
    FAILED;

    /**
     * 小写契约串（落库与 VO 用）。
     */
    public String lower() {
        return name().toLowerCase();
    }
}
