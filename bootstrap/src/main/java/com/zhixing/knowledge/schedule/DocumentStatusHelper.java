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

package com.zhixing.knowledge.schedule;

import com.zhixing.knowledge.enums.DocumentStatus;

import org.springframework.stereotype.Component;

/**
 * 文档状态辅助：刷新链路对文档状态（pending/running/success/failed）的判定与转换。
 */
@Component
public class DocumentStatusHelper {

    /**
     * 状态枚举转库内小写串。
     */
    public String lower(DocumentStatus status) {
        return status == null ? null : status.name().toLowerCase();
    }

    /**
     * 是否分块成功态（SUCCESS）。
     */
    public boolean isSuccess(String status) {
        return DocumentStatus.SUCCESS.name().equalsIgnoreCase(status);
    }

    /**
     * 是否进行中态（RUNNING）。
     */
    public boolean isRunning(String status) {
        return DocumentStatus.RUNNING.name().equalsIgnoreCase(status);
    }
}
