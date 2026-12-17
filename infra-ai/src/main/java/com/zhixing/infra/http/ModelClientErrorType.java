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
 * 模型客户端错误类型：供应商调用失败的可分类归因（供路由层降级策略与日志归因使用）。
 */
public enum ModelClientErrorType {

    /**
     * 网络故障（连接失败/IO 中断）。
     */
    NETWORK,

    /**
     * HTTP 非 2xx（供应商返回错误状态）。
     */
    HTTP_STATUS,

    /**
     * 限流拒绝（HTTP 429）。
     */
    RATE_LIMITED,

    /**
     * 鉴权失败（HTTP 401/403——key 缺失或失效）。
     */
    AUTH_FAILED,

    /**
     * 响应解析失败（结构不符/非法载荷）。
     */
    PARSE,

    /**
     * 调用超时。
     */
    TIMEOUT,

    /**
     * 未归类失败。
     */
    UNKNOWN;

    /**
     * HTTP 状态码归因：429 限流 / 401、403 鉴权 / 其余非 2xx 归 HTTP_STATUS。
     */
    public static ModelClientErrorType fromHttpStatus(int statusCode) {
        if (statusCode == 429) {
            return RATE_LIMITED;
        }
        if (statusCode == 401 || statusCode == 403) {
            return AUTH_FAILED;
        }
        return HTTP_STATUS;
    }
}
