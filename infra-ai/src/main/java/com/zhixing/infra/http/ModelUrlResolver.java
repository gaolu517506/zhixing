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

package com.zhixing.infra.http;

/**
 * 模型端点 URL 解析器：baseUrl + endpointPath 规范化拼接——
 * 容忍 baseUrl 尾斜杠、拒绝不以 / 开头的端点路径（配置错字 fail-fast）。
 */
public final class ModelUrlResolver {

    private ModelUrlResolver() {
    }

    /**
     * 规范化拼接端点 URL：剥离 baseUrl 尾部斜杠，端点路径须以 / 开头。
     *
     * @throws IllegalArgumentException baseUrl 空白或端点路径不以 / 开头
     */
    public static String resolve(String baseUrl, String endpointPath) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("baseUrl 不能为空");
        }
        if (endpointPath == null || !endpointPath.startsWith("/")) {
            throw new IllegalArgumentException("端点路径必须以 / 开头: " + endpointPath);
        }
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return trimmed + endpointPath;
    }
}
