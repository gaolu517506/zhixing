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

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockHttpServletRequest;

import jakarta.servlet.DispatcherType;

/**
 * Sa-Token 拦截器链放行规则单元测试（endpoints §0.6：白名单 + ASYNC/OPTIONS 放行）。
 */
class SaTokenConfigTest {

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
    void whitelistCoversAuthEndpointsAndErrorPage() {
        assertThat(SaTokenConfig.EXCLUDE_PATH_PATTERNS).containsExactly("/auth/**", "/error");
    }

    @Test
    void regularBusinessRequestIsNotSkipped() {
        assertThat(SaTokenConfig.shouldSkip(request(HttpMethod.GET, DispatcherType.REQUEST))).isFalse();
    }

    @Test
    void optionsPreflightIsSkipped() {
        assertThat(SaTokenConfig.shouldSkip(request(HttpMethod.OPTIONS, DispatcherType.REQUEST))).isTrue();
    }

    @Test
    void asyncDispatchIsSkipped() {
        assertThat(SaTokenConfig.shouldSkip(request(HttpMethod.GET, DispatcherType.ASYNC))).isTrue();
    }
}
