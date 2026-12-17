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

package com.zhixing.framework.cache;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * RedisKeySerializer 契约断言（framework-api.md §11.1）：
 * 序列化方向追加前缀（平台默认字符集）——前缀开/关两态；
 * 反序列化按 UTF-8 还原，不做前缀剥离。
 */
class RedisKeySerializerTest {

    @Test
    void serializeShouldAppendPrefixWhenPrefixEnabled() {
        RedisKeySerializer serializer = new RedisKeySerializer();
        ReflectionTestUtils.setField(serializer, "keyPrefix", "dev:");
        assertArrayEquals("dev:user:1".getBytes(), serializer.serialize("user:1"));
    }

    @Test
    void serializeShouldKeepKeyWhenPrefixDisabled() {
        RedisKeySerializer serializer = new RedisKeySerializer();
        // 属性缺失时 @Value 默认空串，即"关"态的运行时形态（bean 本身由 @ConditionalOnProperty 决定是否装配）
        ReflectionTestUtils.setField(serializer, "keyPrefix", "");
        assertArrayEquals("user:1".getBytes(), serializer.serialize("user:1"));
    }

    @Test
    void deserializeShouldRestoreUtf8WithoutStrippingPrefix() {
        RedisKeySerializer serializer = new RedisKeySerializer();
        assertEquals("dev:user:1", serializer.deserialize("dev:user:1".getBytes(StandardCharsets.UTF_8)));
    }
}
