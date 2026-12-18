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

/**
 * 日志安全脱敏（静态纯函数）：API Key 等敏感凭据进日志前的掩码处理——
 * 保留首尾各 4 位可辨识度，中间掩码；短凭据全掩码。null 安全、永不抛异常。
 */
public final class LogSafe {

    /**
     * 掩码后保留的首尾可见长度。
     */
    private static final int VISIBLE_EDGE = 4;

    /**
     * 最短掩码阈值：低于该长度的凭据整体掩码（避免短凭据被边角泄露）。
     */
    private static final int MIN_LENGTH_TO_KEEP_EDGE = 12;

    private static final String FULL_MASK = "****";

    private LogSafe() {
    }

    /**
     * 凭据掩码：长度 ≥ 12 保留首尾各 4 位中间掩码；其余整体 {@code ****}；null 返回 "null"。
     */
    public static String mask(String secret) {
        if (secret == null) {
            return "null";
        }
        if (secret.length() < MIN_LENGTH_TO_KEEP_EDGE) {
            return FULL_MASK;
        }
        return secret.substring(0, VISIBLE_EDGE) + "****"
                + secret.substring(secret.length() - VISIBLE_EDGE);
    }

    /**
     * 鉴权头值掩码（{@code Bearer sk-xxx} 形态 → {@code Bearer ****}）：
     * scheme 保留、凭据整体掩码——鉴权头即完整凭据形态，不做边角保留。
     */
    public static String maskAuthorization(String headerValue) {
        if (headerValue == null) {
            return "null";
        }
        int space = headerValue.indexOf(' ');
        if (space < 0) {
            return FULL_MASK; // 无 scheme 视为完整凭据形态，整体掩码
        }
        return headerValue.substring(0, space + 1) + FULL_MASK;
    }
}
