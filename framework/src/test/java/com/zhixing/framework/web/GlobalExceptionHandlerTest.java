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
import com.zhixing.framework.exception.ClientException;

import org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException;
import org.apache.tomcat.util.http.fileupload.impl.SizeLimitExceededException;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * GlobalExceptionHandler 六类异常行为断言（framework-api.md §10.2）：
 * 每类异常翻译为统一错误结构，未匹配异常兜底为系统执行出错。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void validExceptionHandlerShouldReturnFirstFieldErrorMessage() throws Exception {
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "userRegisterRequest");
        bindingResult.addError(new FieldError("userRegisterRequest", "userName", "用户名不能为空"));
        bindingResult.addError(new FieldError("userRegisterRequest", "password", "密码不能为空"));
        MethodParameter parameter = new MethodParameter(
                getClass().getDeclaredMethod("sampleHandler", String.class), 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(parameter, bindingResult);

        Result<Void> result = handler.validExceptionHandler(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.CLIENT_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("用户名不能为空");
    }

    @Test
    void abstractExceptionHandlerShouldPassThroughExceptionCodeAndMessage() {
        ClientException ex = new ClientException("用户名已存在", BaseErrorCode.USER_NAME_EXIST_ERROR);

        Result<Void> result = handler.abstractException(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.USER_NAME_EXIST_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("用户名已存在");
    }

    @Test
    void notLoginExceptionHandlerShouldReturnFixedMessage() {
        NotLoginException ex = new NotLoginException("account", NotLoginException.NOT_TOKEN, "未能读取到有效 token");

        Result<Void> result = handler.notLoginException(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.CLIENT_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("未登录或登录已过期");
    }

    @Test
    void notRoleExceptionHandlerShouldReturnFixedMessage() {
        NotRoleException ex = new NotRoleException("admin");

        Result<Void> result = handler.notRoleException(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.CLIENT_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("权限不足");
    }

    @Test
    void maxUploadSizeExceededExceptionShouldDistinguishSingleFileLimit() {
        ReflectionTestUtils.setField(handler, "maxFileSize", "50MB");
        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(1024L,
                new IllegalStateException(new FileSizeLimitExceededException(
                        "The field file exceeds its maximum permitted size of 52428800 bytes.", 52428801L, 52428800L)));

        Result<Void> result = handler.maxUploadSizeExceededException(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.CLIENT_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("上传文件大小超过限制，单个文件最大允许 50MB");
    }

    @Test
    void maxUploadSizeExceededExceptionShouldDistinguishRequestSizeLimit() {
        ReflectionTestUtils.setField(handler, "maxRequestSize", "100MB");
        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(1024L,
                new SizeLimitExceededException(
                        "the request was rejected because its size exceeds the configured maximum", 104857601L, 104857600L));

        Result<Void> result = handler.maxUploadSizeExceededException(new MockHttpServletRequest(), ex);

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.CLIENT_ERROR.code());
        assertThat(result.getMessage()).isEqualTo("上传请求大小超过限制，单次请求最大允许 100MB");
    }

    @Test
    void defaultErrorHandlerShouldReturnServiceError() {
        Result<Void> result = handler.defaultErrorHandler(new MockHttpServletRequest(), new RuntimeException("boom"));

        assertThat(result.getCode()).isEqualTo(BaseErrorCode.SERVICE_ERROR.code());
        assertThat(result.getMessage()).isEqualTo(BaseErrorCode.SERVICE_ERROR.message());
    }

    /**
     * 仅为构造 MethodParameter 提供带参方法签名，无实际逻辑。
     */
    @SuppressWarnings("unused")
    private void sampleHandler(String userName) {
    }
}
