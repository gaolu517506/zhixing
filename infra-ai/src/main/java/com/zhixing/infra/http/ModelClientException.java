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

import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;

import lombok.Getter;

/**
 * 模型客户端异常：供应商调用失败的统一异常类型（继承 framework 统一异常体系，
 * 错误码固定 C000001「调用第三方服务出错」），携带可分类归因的 {@link ModelClientErrorType}。
 */
@Getter
public class ModelClientException extends RemoteException {

    private final ModelClientErrorType errorType;

    public ModelClientException(ModelClientErrorType errorType, String message) {
        super(message, BaseErrorCode.REMOTE_ERROR);
        this.errorType = errorType;
    }

    public ModelClientException(ModelClientErrorType errorType, String message, Throwable cause) {
        super(message, cause, BaseErrorCode.REMOTE_ERROR);
        this.errorType = errorType;
    }
}
