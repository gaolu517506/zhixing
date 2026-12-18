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
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.DispatcherType;

/**
 * 用户上下文拦截器单元测试：ASYNC/OPTIONS 跳过（不触库）、登录态装填 UserContext（含默认头像回落）、
 * afterCompletion 清理 ThreadLocal。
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
    void preHandleFillsUserContextFromLoginId() {
        UserDO user = UserDO.builder()
                .id("u-1")
                .username("alice")
                .role("user")
                .avatar("https://cdn.example/avatar.png")
                .build();
        when(userMapper.selectById("u-1")).thenReturn(user);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsString).thenReturn("u-1");

            boolean passed = interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), null);

            assertThat(passed).isTrue();
            LoginUser ctx = UserContext.get();
            assertThat(ctx).isNotNull();
            assertThat(ctx.getUserId()).isEqualTo("u-1");
            assertThat(ctx.getUsername()).isEqualTo("alice");
            assertThat(ctx.getRole()).isEqualTo("user");
            assertThat(ctx.getAvatar()).isEqualTo("https://cdn.example/avatar.png");
        }
    }

    @Test
    void preHandleFallsBackToDefaultAvatarWhenAvatarBlank() {
        UserDO user = UserDO.builder().id("u-2").username("bob").role("user").avatar("  ").build();
        when(userMapper.selectById("u-2")).thenReturn(user);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsString).thenReturn("u-2");

            interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), null);

            assertThat(UserContext.get().getAvatar()).isEqualTo(UserContextInterceptor.DEFAULT_AVATAR);
        }
    }

    @Test
    void afterCompletionClearsThreadLocal() {
        UserContext.set(LoginUser.builder().userId("u-1").username("alice").role("user").build());
        assertThat(UserContext.hasUser()).isTrue();

        interceptor.afterCompletion(new MockHttpServletRequest(), new MockHttpServletResponse(), null, null);

        assertThat(UserContext.hasUser()).isFalse();
    }
}
