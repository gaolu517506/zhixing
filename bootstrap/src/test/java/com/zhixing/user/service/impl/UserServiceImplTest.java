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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.framework.exception.ClientException;
import com.zhixing.user.controller.request.ChangePasswordRequest;
import com.zhixing.user.controller.request.UserCreateRequest;
import com.zhixing.user.controller.request.UserUpdateRequest;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;

import cn.hutool.crypto.digest.BCrypt;

/**
 * 用户服务单元测试：内置 admin 保护（零部分写入）、用户名唯一、密码 BCrypt 全链路。
 */
class UserServiceImplTest {

    private final UserMapper userMapper = org.mockito.Mockito.mock(UserMapper.class);

    private final UserServiceImpl userService = new UserServiceImpl(userMapper);

    @AfterEach
    void cleanContext() {
        UserContext.clear();
    }

    private UserDO builtinAdmin() {
        return UserDO.builder()
                .id("2001523723396308993")
                .username("admin")
                .password(BCrypt.hashpw("admin", BCrypt.gensalt()))
                .role("admin")
                .build();
    }

    @Test
    void updateBuiltinAdminRejectedWithNoPartialWrite() {
        when(userMapper.selectById("2001523723396308993")).thenReturn(builtinAdmin());

        UserUpdateRequest request = new UserUpdateRequest();
        request.setUsername("hacked");
        request.setPassword("hacked");
        request.setRole("user");
        request.setAvatar("https://a.example/x.png");

        assertThatThrownBy(() -> userService.update("2001523723396308993", request))
                .isInstanceOfSatisfying(ClientException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("A000001");
                    assertThat(ex.getErrorMessage()).isEqualTo("内置管理员账号，禁止该操作");
                });
        // 零部分写入：唯一性查询与更新都未发生
        verify(userMapper, never()).updateById(any(UserDO.class));
        verify(userMapper, never()).selectCount(any());
    }

    @Test
    void deleteBuiltinAdminRejectedWithNoPartialWrite() {
        when(userMapper.selectById("2001523723396308993")).thenReturn(builtinAdmin());

        assertThatThrownBy(() -> userService.delete("2001523723396308993"))
                .isInstanceOfSatisfying(ClientException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo("A000001");
                    assertThat(ex.getErrorMessage()).isEqualTo("内置管理员账号，禁止该操作");
                });
        verify(userMapper, never()).deleteById(any(String.class));
    }

    @Test
    void createUserHashesPasswordAndReturnsId() {
        when(userMapper.selectCount(any())).thenReturn(0L);
        // 模拟 MyBatis-Plus ASSIGN_ID 主键回填
        doAnswer(inv -> {
            inv.getArgument(0, UserDO.class).setId("710000000000000001");
            return 1;
        }).when(userMapper).insert(any(UserDO.class));

        UserCreateRequest request = new UserCreateRequest();
        request.setUsername("alice");
        request.setPassword("plain-pass");
        request.setRole("user");

        String id = userService.create(request);

        assertThat(id).isNotBlank();
        ArgumentCaptor<UserDO> captor = ArgumentCaptor.forClass(UserDO.class);
        verify(userMapper).insert(captor.capture());
        UserDO inserted = captor.getValue();
        assertThat(inserted.getUsername()).isEqualTo("alice");
        // 哈希存储：非明文、BCrypt 格式、可校验通过
        assertThat(inserted.getPassword()).isNotEqualTo("plain-pass");
        assertThat(inserted.getPassword()).startsWith("$2a$");
        assertThat(BCrypt.checkpw("plain-pass", inserted.getPassword())).isTrue();
    }

    @Test
    void createUserWithDuplicatedUsernameRejected() {
        when(userMapper.selectCount(any())).thenReturn(1L);

        UserCreateRequest request = new UserCreateRequest();
        request.setUsername("alice");
        request.setPassword("x");

        assertThatThrownBy(() -> userService.create(request))
                .isInstanceOfSatisfying(ClientException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo("A000111"));
        verify(userMapper, never()).insert(any(UserDO.class));
    }

    @Test
    void updateRegularUserHashesNewPassword() {
        UserDO user = UserDO.builder().id("u-1").username("alice")
                .password(BCrypt.hashpw("old", BCrypt.gensalt())).role("user").build();
        when(userMapper.selectById("u-1")).thenReturn(user);

        UserUpdateRequest request = new UserUpdateRequest();
        request.setPassword("new-pass");

        userService.update("u-1", request);

        ArgumentCaptor<UserDO> captor = ArgumentCaptor.forClass(UserDO.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(captor.getValue().getPassword()).startsWith("$2a$");
        assertThat(BCrypt.checkpw("new-pass", captor.getValue().getPassword())).isTrue();
    }

    @Test
    void updateWithDuplicatedUsernameRejected() {
        UserDO user = UserDO.builder().id("u-1").username("alice").role("user").build();
        when(userMapper.selectById("u-1")).thenReturn(user);
        when(userMapper.selectCount(any())).thenReturn(1L);

        UserUpdateRequest request = new UserUpdateRequest();
        request.setUsername("bob");

        assertThatThrownBy(() -> userService.update("u-1", request))
                .isInstanceOfSatisfying(ClientException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo("A000111"));
        verify(userMapper, never()).updateById(any(UserDO.class));
    }

    @Test
    void changePasswordVerifiesOldPasswordBeforeWrite() {
        String hashed = BCrypt.hashpw("current-pass", BCrypt.gensalt());
        UserDO user = UserDO.builder().id("u-1").username("alice").password(hashed).role("user").build();
        when(userMapper.selectById("u-1")).thenReturn(user);
        UserContext.set(LoginUser.builder().userId("u-1").username("alice").role("user").build());

        ChangePasswordRequest wrong = new ChangePasswordRequest();
        wrong.setCurrentPassword("not-my-pass");
        wrong.setNewPassword("new-pass");
        assertThatThrownBy(() -> userService.changePassword(wrong))
                .isInstanceOf(ClientException.class);
        verify(userMapper, never()).updateById(any(UserDO.class));

        ChangePasswordRequest correct = new ChangePasswordRequest();
        correct.setCurrentPassword("current-pass");
        correct.setNewPassword("new-pass");
        userService.changePassword(correct);

        ArgumentCaptor<UserDO> captor = ArgumentCaptor.forClass(UserDO.class);
        verify(userMapper).updateById(captor.capture());
        assertThat(BCrypt.checkpw("new-pass", captor.getValue().getPassword())).isTrue();
    }
}
