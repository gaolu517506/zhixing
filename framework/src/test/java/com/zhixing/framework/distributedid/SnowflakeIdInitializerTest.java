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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * SnowflakeIdInitializer 行为契约（framework-api.md §7.2）：
 * @PostConstruct 经 DefaultRedisScript（lua/snowflake_init.lua）执行 Lua 得
 * {workerId, datacenterId}，成功写入 Hutool 单例容器；列表空或 size != 2、
 * Redis 调用失败均包装为 RuntimeException("分布式Snowflake初始化失败")。
 * StringRedisTemplate 以覆写脚本调用的测试替身打桩，不真连 Redis。
 */
class SnowflakeIdInitializerTest {

    private CapturingRedisTemplate stringRedisTemplate;
    private RedisScript<?> capturedScript;
    private Object luaResult;
    private RuntimeException luaError;

    /**
     * 测试替身：覆写脚本调用入口，返回预设结果并捕获传入的 RedisScript，
     * 等价于 Mockito 对 execute 的打桩（脚本捕获 + 结果注入 + 异常注入）。
     */
    private final class CapturingRedisTemplate extends StringRedisTemplate {

        @Override
        public <T> T execute(RedisScript<T> script, List<String> keys, Object... args) {
            capturedScript = script;
            if (luaError != null) {
                throw luaError;
            }
            return (T) luaResult;
        }
    }

    @BeforeEach
    void setUp() {
        stringRedisTemplate = new CapturingRedisTemplate();
        capturedScript = null;
        luaResult = null;
        luaError = null;
        Singleton.remove(Snowflake.class);
    }

    @AfterEach
    void tearDown() {
        Singleton.remove(Snowflake.class);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void shouldExecuteLuaScriptAndPutSnowflakeIntoSingleton() throws Exception {
        luaResult = List.of(1L, 2L);

        new SnowflakeIdInitializer(stringRedisTemplate).init();

        DefaultRedisScript<List> script = (DefaultRedisScript<List>) capturedScript;
        assertEquals(List.class, script.getResultType());
        assertEquals(readLuaScript(), script.getScriptAsString());

        Snowflake snowflake = Singleton.get(Snowflake.class);
        long id = snowflake.nextId();
        assertEquals(1L, snowflake.getWorkerId(id));
        assertEquals(2L, snowflake.getDataCenterId(id));
    }

    @Test
    void shouldThrowWrappedWhenResultIsEmpty() {
        luaResult = Collections.emptyList();

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new SnowflakeIdInitializer(stringRedisTemplate).init());

        assertEquals("分布式Snowflake初始化失败", exception.getMessage());
        assertEquals("从Redis获取WorkerId和DataCenterId失败", exception.getCause().getMessage());
    }

    @Test
    void shouldThrowWrappedWhenResultSizeIsNotTwo() {
        luaResult = List.of(7L);

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new SnowflakeIdInitializer(stringRedisTemplate).init());

        assertEquals("分布式Snowflake初始化失败", exception.getMessage());
        assertEquals("从Redis获取WorkerId和DataCenterId失败", exception.getCause().getMessage());
    }

    @Test
    void shouldWrapFailureWhenRedisCallFails() {
        luaError = new RuntimeException("Redis 连接失败");

        RuntimeException exception = assertThrows(RuntimeException.class,
                () -> new SnowflakeIdInitializer(stringRedisTemplate).init());

        assertEquals("分布式Snowflake初始化失败", exception.getMessage());
        assertEquals("Redis 连接失败", exception.getCause().getMessage());
    }

    private String readLuaScript() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/lua/snowflake_init.lua")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
