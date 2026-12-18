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

package com.zhixing.user.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.zhixing.framework.exception.ClientException;
import com.zhixing.user.controller.request.LoginRequest;
import com.zhixing.user.controller.vo.LoginVO;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.BCrypt;

/**
 * 认证服务单元测试：登录成功签发会话（StpUtil 静态打桩）/ 登录失败统一 A000001 / 登出清会话。
 */
class AuthServiceImplTest {

    private final UserMapper userMapper = mock(UserMapper.class);

    private final AuthServiceImpl authService = new AuthServiceImpl(userMapper);

    private LoginRequest login(String username, String password) {
        LoginRequest request = new LoginRequest();
        request.setUsername(username);
        request.setPassword(password);
        return request;
    }

    @Test
    void loginSuccessSignsTokenAndReturnsLoginVO() {
        UserDO user = UserDO.builder()
                .id("2001523723396308993")
                .username("admin")
                .password(BCrypt.hashpw("admin", BCrypt.gensalt()))
                .role("admin")
                .avatar("https://cdn.example/avatar.png")
                .build();
        when(userMapper.selectOne(any())).thenReturn(user);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn("token-uuid-1");

            LoginVO vo = authService.login(login("admin", "admin"));

            assertThat(vo.getUserId()).isEqualTo("2001523723396308993");
            assertThat(vo.getRole()).isEqualTo("admin");
            assertThat(vo.getToken()).isEqualTo("token-uuid-1");
            assertThat(vo.getAvatar()).isEqualTo("https://cdn.example/avatar.png");
            // 登录会话以用户 ID 签发
            stp.verify(() -> StpUtil.login("2001523723396308993"));
        }
    }

    @Test
    void logoutClearsSession() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            authService.logout();

            stp.verify(StpUtil::logout);
        }
    }

    @Test
    void loginWithUnknownUsernameRejected() {
        when(userMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> authService.login(login("ghost", "whatever")))
                .isInstanceOfSatisfying(ClientException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("A000001");
                    assertThat(ex.getErrorMessage()).isEqualTo("用户名不存在或密码错误");
                });
    }

    @Test
    void loginWithWrongPasswordRejected() {
        UserDO user = UserDO.builder()
                .id("2001523723396308993")
                .username("admin")
                // 种子内置管理员语义：明文 admin 经 BCrypt 哈希存储，登录走 BCrypt 校验
                .password(BCrypt.hashpw("admin", BCrypt.gensalt()))
                .role("admin")
                .build();
        when(userMapper.selectOne(any())).thenReturn(user);

        assertThatThrownBy(() -> authService.login(login("admin", "wrong-pass")))
                .isInstanceOfSatisfying(ClientException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("A000001");
                    assertThat(ex.getErrorMessage()).isEqualTo("用户名不存在或密码错误");
                });
    }
}
