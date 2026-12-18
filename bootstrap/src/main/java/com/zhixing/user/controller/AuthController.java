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

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zhixing.framework.convention.Result;
import com.zhixing.framework.web.Results;
import com.zhixing.user.controller.request.LoginRequest;
import com.zhixing.user.controller.vo.LoginVO;
import com.zhixing.user.service.AuthService;

import lombok.RequiredArgsConstructor;

/**
 * 认证端点（免认证白名单 /auth/**）。
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    /**
     * POST /auth/login — 用户登录，签发 simple-uuid token。
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@RequestBody LoginRequest request) {
        return Results.success(authService.login(request));
    }

    /**
     * POST /auth/logout — 用户登出，清除会话。
     */
    @PostMapping("/logout")
    public Result<Void> logout() {
        authService.logout();
        return Results.success();
    }
}
