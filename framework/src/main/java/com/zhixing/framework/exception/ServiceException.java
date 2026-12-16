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

package com.zhixing.framework.exception;

import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.errorcode.IErrorCode;

/**
 * 服务端运行异常（B 类错误）。
 */
public class ServiceException extends AbstractException {

    public ServiceException(String message) {
        this(message, BaseErrorCode.SERVICE_ERROR);
    }

    public ServiceException(IErrorCode errorCode) {
        super(null, null, errorCode);
    }

    public ServiceException(String message, IErrorCode errorCode) {
        super(message, null, errorCode);
    }

    public ServiceException(String message, Throwable throwable, IErrorCode errorCode) {
        super(message, throwable, errorCode);
    }

    @Override
    public String toString() {
        return String.format("ServiceException{code='%s',message='%s'}", errorCode, errorMessage);
    }
}
