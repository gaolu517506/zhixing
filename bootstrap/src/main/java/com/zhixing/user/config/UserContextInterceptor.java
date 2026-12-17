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

import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.HandlerInterceptor;

import com.zhixing.framework.context.LoginUser;
import com.zhixing.framework.context.UserContext;
import com.zhixing.user.dao.entity.UserDO;
import com.zhixing.user.dao.mapper.UserMapper;

import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 用户上下文拦截器：登录 ID → 查用户表 → 填充 UserContext（userId/username/role/avatar），
 * afterCompletion 清理 ThreadLocal。跳过 ASYNC 异步调度与 OPTIONS 预检。
 */
@Component
@RequiredArgsConstructor
public class UserContextInterceptor implements HandlerInterceptor {

    /**
     * 默认头像 URL（avatar 为空时回落，与种子内置管理员头像一致，取值同 schema §5.1）。
     */
    public static final String DEFAULT_AVATAR =
            "https://static.deepseek.com/user-avatar/G_6cuD8GbD53VwGRwisvCsZ6";

    private final UserMapper userMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (skip(request)) {
            return true;
        }
        String loginId = StpUtil.getLoginIdAsString();
        UserDO user = userMapper.selectById(loginId);
        if (user != null) {
            UserContext.set(LoginUser.builder()
                    .userId(user.getId())
                    .username(user.getUsername())
                    .role(user.getRole())
                    .avatar(StringUtils.hasText(user.getAvatar()) ? user.getAvatar() : DEFAULT_AVATAR)
                    .build());
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
            Exception ex) {
        UserContext.clear();
    }

    private boolean skip(HttpServletRequest request) {
        return DispatcherType.ASYNC.equals(request.getDispatcherType())
                || HttpMethod.OPTIONS.matches(request.getMethod());
    }
}
