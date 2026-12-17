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

package com.zhixing.infra.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 日志安全脱敏断言：长凭据首尾 4 位保留、短凭据全掩码、Bearer 头形态掩码、null 安全。
 */
class LogSafeTest {

    @Test
    void longSecretKeepsVisibleEdges() {
        String secret = "sk-1234567890abcdefg";
        assertEquals("sk-1****defg", LogSafe.mask(secret));
    }

    @Test
    void shortSecretFullyMasked() {
        assertEquals("****", LogSafe.mask("sk-short"));
        assertEquals("****", LogSafe.mask("12345678901"), "11 位低于阈值整体掩码");
    }

    @Test
    void nullIsSafe() {
        assertEquals("null", LogSafe.mask(null));
        assertEquals("null", LogSafe.maskAuthorization(null));
    }

    @Test
    void authorizationHeaderMaskedAfterScheme() {
        assertEquals("Bearer ****", LogSafe.maskAuthorization("Bearer sk-1234567890abcdefg"));
        assertEquals("Bearer ****", LogSafe.maskAuthorization("Bearer short"));
        assertEquals("****", LogSafe.maskAuthorization("sk-1234567890abcdefg"), "无 scheme 按裸凭据掩码");
    }
}
