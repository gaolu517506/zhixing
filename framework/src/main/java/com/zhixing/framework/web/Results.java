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

package com.zhixing.framework.web;

import com.zhixing.framework.convention.Result;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.AbstractException;

/**
 * Result 静态工厂集合；两个 failure 重载为包级可见，跨包不可直接调用。
 */
public final class Results {

    private Results() {
    }

    public static Result<Void> success() {
        return new Result<Void>().setCode(Result.SUCCESS_CODE);
    }

    public static <T> Result<T> success(T data) {
        return new Result<T>().setCode(Result.SUCCESS_CODE).setData(data);
    }

    public static Result<Void> failure() {
        return failure(BaseErrorCode.SERVICE_ERROR.code(), BaseErrorCode.SERVICE_ERROR.message());
    }

    static Result<Void> failure(AbstractException abstractException) {
        String errorCode = abstractException.getErrorCode() != null
                ? abstractException.getErrorCode()
                : BaseErrorCode.SERVICE_ERROR.code();
        String errorMessage = abstractException.getErrorMessage() != null
                ? abstractException.getErrorMessage()
                : BaseErrorCode.SERVICE_ERROR.message();
        return failure(errorCode, errorMessage);
    }

    static Result<Void> failure(String errorCode, String errorMessage) {
        return new Result<Void>().setCode(errorCode).setMessage(errorMessage);
    }
}
