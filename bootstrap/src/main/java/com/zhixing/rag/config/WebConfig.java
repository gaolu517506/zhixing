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

package com.zhixing.rag.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.zhixing.user.config.SaTokenConfig;
import com.zhixing.user.config.UserContextInterceptor;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

/**
 * 三段拦截器链装配（车道例外，endpoints §0.6 顺序冻结）：
 * SaToken 登录拦截 → DemoMode 只读拦截 → UserContext 上下文装填。
 * 白名单与放行规则统一取自 SaTokenConfig。
 */
@Configuration
@RequiredArgsConstructor
@EnableConfigurationProperties(DemoModeProperties.class)
public class WebConfig implements WebMvcConfigurer {

    private final DemoModeInterceptor demoModeInterceptor;

    private final UserContextInterceptor userContextInterceptor;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new SaInterceptor(handle -> StpUtil.checkLogin()) {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws Exception {
                if (SaTokenConfig.shouldSkip(request)) {
                    return true;
                }
                return super.preHandle(request, response, handler);
            }
        }).addPathPatterns("/**").excludePathPatterns(SaTokenConfig.EXCLUDE_PATH_PATTERNS);
        registry.addInterceptor(demoModeInterceptor)
                .addPathPatterns("/**").excludePathPatterns(SaTokenConfig.EXCLUDE_PATH_PATTERNS);
        registry.addInterceptor(userContextInterceptor)
                .addPathPatterns("/**").excludePathPatterns(SaTokenConfig.EXCLUDE_PATH_PATTERNS);
    }
}
