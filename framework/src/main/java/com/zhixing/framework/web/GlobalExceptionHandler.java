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

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotRoleException;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.AbstractException;

import jakarta.servlet.http.HttpServletRequest;

import org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;

/**
 * 全局异常处理器：全部端点的统一错误出口。
 * 六类异常各自翻译为统一错误结构，未匹配异常兜底为系统执行出错。
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Value("${spring.servlet.multipart.max-file-size:50MB}")
    private String maxFileSize;

    @Value("${spring.servlet.multipart.max-request-size:100MB}")
    private String maxRequestSize;

    @SneakyThrows
    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public Result<Void> validExceptionHandler(HttpServletRequest request, MethodArgumentNotValidException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String exceptionStr = fieldError.getDefaultMessage();
        log.warn("参数校验异常: URL[{}], 提示: {}", request.getRequestURL(), exceptionStr);
        return Results.failure(BaseErrorCode.CLIENT_ERROR.code(), exceptionStr);
    }

    @ExceptionHandler(value = {AbstractException.class})
    public Result<Void> abstractException(HttpServletRequest request, AbstractException ex) {
        log.warn("业务异常: URL[{}], code: {}, message: {}", request.getRequestURL(), ex.getErrorCode(), ex.getErrorMessage());
        return Results.failure(ex);
    }

    @ExceptionHandler(value = NotLoginException.class)
    public Result<Void> notLoginException(HttpServletRequest request, NotLoginException ex) {
        log.warn("未登录异常: URL[{}]", request.getRequestURL());
        return Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "未登录或登录已过期");
    }

    @ExceptionHandler(value = NotRoleException.class)
    public Result<Void> notRoleException(HttpServletRequest request, NotRoleException ex) {
        log.warn("无角色异常: URL[{}], 需要角色: {}", request.getRequestURL(), ex.getRole());
        return Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "权限不足");
    }

    @ExceptionHandler(value = MaxUploadSizeExceededException.class)
    public Result<Void> maxUploadSizeExceededException(HttpServletRequest request, MaxUploadSizeExceededException ex) {
        if (isFileSizeLimitExceeded(ex)) {
            log.warn("上传文件大小超过限制: URL[{}]", request.getRequestURL());
            return Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "上传文件大小超过限制，单个文件最大允许 " + maxFileSize);
        }
        log.warn("上传请求大小超过限制: URL[{}]", request.getRequestURL());
        return Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "上传请求大小超过限制，单次请求最大允许 " + maxRequestSize);
    }

    @ExceptionHandler(value = Throwable.class)
    public Result<Void> defaultErrorHandler(HttpServletRequest request, Throwable throwable) {
        log.error("系统执行出错: URL[{}]", request.getRequestURL(), throwable);
        return Results.failure();
    }

    /**
     * 判断上传超限是否为单文件超限：cause 链中存在 IllegalStateException
     * 包装 FileSizeLimitExceededException（tomcat 解析单文件时抛出）即视为单文件超限；
     * 其余（请求级 SizeLimitExceededException 等）按请求级超限处理。
     */
    private boolean isFileSizeLimitExceeded(MaxUploadSizeExceededException ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof IllegalStateException
                    && current.getCause() instanceof FileSizeLimitExceededException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
