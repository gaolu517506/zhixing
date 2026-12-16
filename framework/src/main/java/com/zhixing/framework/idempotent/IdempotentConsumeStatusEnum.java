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

package com.zhixing.framework.idempotent;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * MQ 消费防重状态枚举。
 */
@RequiredArgsConstructor
public enum IdempotentConsumeStatusEnum {

    CONSUMING("0"),

    CONSUMED("1");

    @Getter
    private final String code;

    public static boolean isError(String consumeStatus) {
        return CONSUMING.getCode().equals(consumeStatus);
    }
}
