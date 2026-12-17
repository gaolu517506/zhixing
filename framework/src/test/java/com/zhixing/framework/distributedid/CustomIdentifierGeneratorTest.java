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

package com.zhixing.framework.distributedid;

import cn.hutool.core.lang.Singleton;
import cn.hutool.core.lang.Snowflake;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * CustomIdentifierGenerator 行为契约（framework-api.md §7.1）：
 * nextId/nextUUID 均委托 Hutool 全局 Snowflake 单例
 * （IdUtil.getSnowflakeNextId / IdUtil.getSnowflakeNextIdStr）。
 * 以 Mockito 打桩 Snowflake 并置入单例容器验证委托关系。
 */
class CustomIdentifierGeneratorTest {

    private final CustomIdentifierGenerator generator = new CustomIdentifierGenerator();

    @AfterEach
    void tearDown() {
        Singleton.remove(Snowflake.class);
    }

    @Test
    void nextIdShouldDelegateToHutoolGlobalSnowflake() {
        Snowflake snowflake = mock(Snowflake.class);
        when(snowflake.nextId()).thenReturn(123456789L);
        Singleton.put(snowflake);

        assertEquals(123456789L, generator.nextId(new Object()).longValue());
        verify(snowflake).nextId();
    }

    @Test
    void nextUUIDShouldDelegateToHutoolGlobalSnowflake() {
        Snowflake snowflake = mock(Snowflake.class);
        when(snowflake.nextIdStr()).thenReturn("next-id-str");
        Singleton.put(snowflake);

        assertEquals("next-id-str", generator.nextUUID(new Object()));
        verify(snowflake).nextIdStr();
    }
}
