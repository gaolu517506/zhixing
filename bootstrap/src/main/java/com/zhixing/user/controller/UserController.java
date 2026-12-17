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

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.user.controller.request.ChangePasswordRequest;
import com.zhixing.user.controller.request.UserCreateRequest;
import com.zhixing.user.controller.request.UserPageRequest;
import com.zhixing.user.controller.request.UserUpdateRequest;
import com.zhixing.user.controller.vo.CurrentUserVO;
import com.zhixing.user.controller.vo.UserVO;
import com.zhixing.user.service.UserService;

import cn.dev33.satoken.stp.StpUtil;
import lombok.RequiredArgsConstructor;

/**
 * 用户端点：用户管理 4 端点显式要求 admin 角色，其余仅要求登录态。
 */
@RestController
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    /**
     * GET /user/me — 当前登录用户。
     */
    @GetMapping("/user/me")
    public Result<CurrentUserVO> me() {
        return Results.success(userService.currentUser());
    }

    /**
     * GET /users — 分页查询用户（需登录 + admin 角色）。
     */
    @GetMapping("/users")
    public Result<IPage<UserVO>> page(UserPageRequest request) {
        StpUtil.checkRole("admin");
        return Results.success(userService.page(request));
    }

    /**
     * POST /users — 创建用户（需登录 + admin 角色），返回新用户 ID。
     */
    @PostMapping("/users")
    public Result<String> create(@RequestBody UserCreateRequest request) {
        StpUtil.checkRole("admin");
        return Results.success(userService.create(request));
    }

    /**
     * PUT /users/{id} — 更新用户（需登录 + admin 角色；内置 admin 拒绝）。
     */
    @PutMapping("/users/{id}")
    public Result<Void> update(@PathVariable String id, @RequestBody UserUpdateRequest request) {
        StpUtil.checkRole("admin");
        userService.update(id, request);
        return Results.success();
    }

    /**
     * DELETE /users/{id} — 删除用户（需登录 + admin 角色；内置 admin 拒绝）。
     */
    @DeleteMapping("/users/{id}")
    public Result<Void> delete(@PathVariable String id) {
        StpUtil.checkRole("admin");
        userService.delete(id);
        return Results.success();
    }

    /**
     * PUT /user/password — 修改当前用户密码（需登录，无角色要求）。
     */
    @PutMapping("/user/password")
    public Result<Void> changePassword(@RequestBody ChangePasswordRequest request) {
        userService.changePassword(request);
        return Results.success();
    }
}
