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

package com.zhixing.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.zhixing.framework.convention.Result;
import com.zhixing.user.controller.request.UserCreateRequest;
import com.zhixing.user.controller.request.UserPageRequest;
import com.zhixing.user.controller.request.UserUpdateRequest;
import com.zhixing.user.controller.vo.UserVO;
import com.zhixing.user.service.UserService;

import cn.dev33.satoken.exception.NotRoleException;
import cn.dev33.satoken.stp.StpUtil;

/**
 * 用户管理 4 端点鉴权场景：admin 角色通过（调用服务并包装 Result）/ 非 admin 拒绝（NotRoleException，服务零调用）。
 * 拒绝由 GlobalExceptionHandler 映射为 A000001「权限不足」（framework 测试已覆盖）。
 */
class UserControllerAuthTest {

    private final UserService userService = mock(UserService.class);

    private final UserController controller = new UserController(userService);

    // ---------- GET /users ----------

    @Test
    void pageUsersPassesForAdmin() {
        UserPageRequest request = new UserPageRequest();
        Page<UserVO> page = new Page<>(1, 10);
        page.setRecords(List.of(UserVO.builder().id("u-1").username("alice").role("user").build()));
        when(userService.page(request)).thenReturn(page);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            Result<IPage<UserVO>> result = controller.page(request);

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getData().getRecords()).hasSize(1);
            assertThat(result.getData().getRecords().get(0).getUsername()).isEqualTo("alice");
            stp.verify(() -> StpUtil.checkRole("admin"));
        }
    }

    @Test
    void pageUsersRejectedWithoutAdminRole() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkRole("admin")).thenThrow(new NotRoleException("admin"));

            assertThatThrownBy(() -> controller.page(new UserPageRequest()))
                    .isInstanceOf(NotRoleException.class);
            verify(userService, never()).page(any());
        }
    }

    // ---------- POST /users ----------

    @Test
    void createUserPassesForAdmin() {
        UserCreateRequest request = new UserCreateRequest();
        request.setUsername("bob");
        request.setPassword("secret");
        request.setRole("user");
        when(userService.create(request)).thenReturn("900000000000000001");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            Result<String> result = controller.create(request);

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.getData()).isEqualTo("900000000000000001");
            stp.verify(() -> StpUtil.checkRole("admin"));
        }
    }

    @Test
    void createUserRejectedWithoutAdminRole() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkRole("admin")).thenThrow(new NotRoleException("admin"));

            assertThatThrownBy(() -> controller.create(new UserCreateRequest()))
                    .isInstanceOf(NotRoleException.class);
            verify(userService, never()).create(any());
        }
    }

    // ---------- PUT /users/{id} ----------

    @Test
    void updateUserPassesForAdmin() {
        UserUpdateRequest request = new UserUpdateRequest();
        request.setRole("admin");

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            Result<Void> result = controller.update("u-1", request);

            assertThat(result.isSuccess()).isTrue();
            verify(userService).update("u-1", request);
            stp.verify(() -> StpUtil.checkRole("admin"));
        }
    }

    @Test
    void updateUserRejectedWithoutAdminRole() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkRole("admin")).thenThrow(new NotRoleException("admin"));

            assertThatThrownBy(() -> controller.update("u-1", new UserUpdateRequest()))
                    .isInstanceOf(NotRoleException.class);
            verify(userService, never()).update(any(), any());
        }
    }

    // ---------- DELETE /users/{id} ----------

    @Test
    void deleteUserPassesForAdmin() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            Result<Void> result = controller.delete("u-1");

            assertThat(result.isSuccess()).isTrue();
            verify(userService).delete("u-1");
            stp.verify(() -> StpUtil.checkRole("admin"));
        }
    }

    @Test
    void deleteUserRejectedWithoutAdminRole() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.checkRole("admin")).thenThrow(new NotRoleException("admin"));

            assertThatThrownBy(() -> controller.delete("u-1"))
                    .isInstanceOf(NotRoleException.class);
            verify(userService, never()).delete(any());
        }
    }
}
