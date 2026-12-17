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

package com.zhixing.user.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.user.dao.mapper.UserMapper;

import jakarta.servlet.DispatcherType;

/**
 * 用户上下文拦截器单元测试：ASYNC/OPTIONS 跳过（不触库）、afterCompletion 清理 ThreadLocal。
 * 登录态装填路径依赖 Sa-Token Web 上下文，由 #23 集成测试覆盖。
 */
class UserContextInterceptorTest {

    private final UserMapper userMapper = mock(UserMapper.class);

    private final UserContextInterceptor interceptor = new UserContextInterceptor(userMapper);

    @AfterEach
    void cleanContext() {
        UserContext.clear();
    }

    private MockHttpServletRequest request(HttpMethod method, DispatcherType dispatcherType) {
        MockHttpServletRequest request = new MockHttpServletRequest() {
            @Override
            public DispatcherType getDispatcherType() {
                return dispatcherType;
            }
        };
        request.setMethod(method.name());
        return request;
    }

    @Test
    void optionsRequestSkipsWithoutTouchingDatabase() {
        boolean passed = interceptor.preHandle(request(HttpMethod.OPTIONS, DispatcherType.REQUEST),
                new MockHttpServletResponse(), null);

        assertThat(passed).isTrue();
        verify(userMapper, never()).selectById(any(String.class));
        assertThat(UserContext.hasUser()).isFalse();
    }

    @Test
    void asyncDispatchSkipsWithoutTouchingDatabase() {
        boolean passed = interceptor.preHandle(request(HttpMethod.GET, DispatcherType.ASYNC),
                new MockHttpServletResponse(), null);

        assertThat(passed).isTrue();
        verify(userMapper, never()).selectById(any(String.class));
    }

    @Test
    void afterCompletionClearsThreadLocal() {
        UserContext.set(LoginUser.builder().userId("u-1").username("alice").role("user").build());
        assertThat(UserContext.hasUser()).isTrue();

        interceptor.afterCompletion(new MockHttpServletRequest(), new MockHttpServletResponse(), null, null);

        assertThat(UserContext.hasUser()).isFalse();
    }
}
