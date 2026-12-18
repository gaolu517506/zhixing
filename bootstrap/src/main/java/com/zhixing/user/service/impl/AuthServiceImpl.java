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

import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.framework.exception.ClientException;
import com.zhixing.user.controller.request.LoginRequest;
import com.zhixing.user.controller.vo.LoginVO;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;
import com.zhixing.user.service.AuthService;

import cn.dev33.satoken.stp.StpUtil;
import cn.hutool.crypto.digest.BCrypt;
import lombok.RequiredArgsConstructor;

/**
 * 认证服务实现。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserMapper userMapper;

    @Override
    public LoginVO login(LoginRequest request) {
        UserDO user = userMapper.selectOne(
                Wrappers.<UserDO>lambdaQuery().eq(UserDO::getUsername, request.getUsername()));
        // 用户名不存在与密码错误统一口径，避免用户名枚举
        if (user == null || !BCrypt.checkpw(request.getPassword(), user.getPassword())) {
            throw new ClientException("用户名不存在或密码错误");
        }
        StpUtil.login(user.getId());
        return LoginVO.builder()
                .userId(user.getId())
                .role(user.getRole())
                .token(StpUtil.getTokenValue())
                .avatar(user.getAvatar())
                .build();
    }

    @Override
    public void logout() {
        StpUtil.logout();
    }
}
