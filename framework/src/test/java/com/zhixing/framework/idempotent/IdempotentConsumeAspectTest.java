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

package com.zhixing.framework.idempotent;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.zhixing.framework.exception.ServiceException;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * IdempotentConsumeAspect 行为契约断言（§6.4 四条，各一例）：
 * 1. uniqueKey = keyPrefix + SpEL 解析值直接拼接；
 * 2. Lua SET NX GET PX 原子置位，value = CONSUMING("0")，PX = keyTimeout 秒转毫秒；
 * 3. 命中 CONSUMING 抛 ServiceException（触发重试），命中 CONSUMED 返回 null 跳过；
 * 4. 业务成功置位 CONSUMED("1")，业务抛异常删键后原样重抛。
 */
@SuppressWarnings("unchecked")
class IdempotentConsumeAspectTest {

    private static final String UNIQUE_KEY = "test:order-abc";

    private final StringRedisTemplate stringRedisTemplate = mock(StringRedisTemplate.class);

    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);

    private final IdempotentConsumeAspect aspect = new IdempotentConsumeAspect(stringRedisTemplate);

    private final List<String> capturedKeys = new ArrayList<>();

    private final List<String> capturedLuaValue = new ArrayList<>();

    private final List<String> capturedLuaPxMillis = new ArrayList<>();

    private final List<String> removedKeys = new ArrayList<>();

    private String luaReturn;

    @BeforeEach
    void setUp() {
        capturedKeys.clear();
        capturedLuaValue.clear();
        capturedLuaPxMillis.clear();
        removedKeys.clear();
        luaReturn = null;
        // 经 Answer 回调捕获传参（避免与扫描器将 execute/delete 误判为 SQL 拼接的验证写法冲突）
        when(stringRedisTemplate.execute(any(RedisScript.class), anyList(), any(), any())).thenAnswer(invocation -> {
            capturedKeys.addAll((List<String>) invocation.getArgument(1));
            capturedLuaValue.add(invocation.getArgument(2));
            capturedLuaPxMillis.add(invocation.getArgument(3));
            return luaReturn;
        });
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        doAnswer(invocation -> {
            removedKeys.add(invocation.getArgument(0));
            return Boolean.TRUE;
        }).when(stringRedisTemplate).delete(anyString());
    }

    /** 契约 1：uniqueKey = keyPrefix("test:") + SpEL("'order-' + #orderId") → "test:order-abc"。 */
    @Test
    void uniqueKeyShouldConcatenatePrefixAndSpelValue() throws Throwable {
        ProceedingJoinPoint joinPoint = consumeJoinPoint("abc", null);

        aspect.idempotentConsume(joinPoint);

        assertEquals(List.of(UNIQUE_KEY), capturedKeys);
    }

    /** 契约 2：Lua SET NX GET PX，value = CONSUMING("0")，PX = keyTimeout 秒转毫秒。 */
    @Test
    void firstConsumeShouldSetConsumingValueAndPxTimeoutViaLua() throws Throwable {
        ProceedingJoinPoint joinPoint = consumeJoinPoint("abc", null);

        aspect.idempotentConsume(joinPoint);

        assertEquals(IdempotentConsumeStatusEnum.CONSUMING.getCode(), capturedLuaValue.get(0));
        assertEquals(String.valueOf(TimeUnit.SECONDS.toMillis(60L)), capturedLuaPxMillis.get(0));
    }

    /** 契约 3：命中 CONSUMING("0") 抛 ServiceException（触发延迟重试）；命中 CONSUMED("1") 返回 null 跳过。 */
    @Test
    void consumingStatusShouldThrowRetryExceptionAndConsumedStatusShouldSkip() throws Throwable {
        ProceedingJoinPoint retryJoinPoint = consumeJoinPoint("abc", null);
        luaReturn = IdempotentConsumeStatusEnum.CONSUMING.getCode();

        ServiceException exception = assertThrows(ServiceException.class,
                () -> aspect.idempotentConsume(retryJoinPoint));
        assertEquals("消息消费者幂等异常，幂等标识：test:order-abc", exception.getMessage());
        verify(retryJoinPoint, never()).proceed();

        luaReturn = IdempotentConsumeStatusEnum.CONSUMED.getCode();
        ProceedingJoinPoint skipJoinPoint = consumeJoinPoint("abc", null);

        assertNull(aspect.idempotentConsume(skipJoinPoint));
        verify(skipJoinPoint, never()).proceed();
    }

    /** 契约 4：业务成功置位 CONSUMED("1")（keyTimeout 秒）；业务抛异常删键并原样重抛。 */
    @Test
    void successShouldMarkConsumedAndFailureShouldRemoveKeyThenRethrow() throws Throwable {
        ProceedingJoinPoint successJoinPoint = consumeJoinPoint("abc", null);

        assertEquals("done", aspect.idempotentConsume(successJoinPoint));
        verify(valueOperations).set(UNIQUE_KEY, IdempotentConsumeStatusEnum.CONSUMED.getCode(),
                60L, TimeUnit.SECONDS);

        RuntimeException boom = new RuntimeException("boom");
        ProceedingJoinPoint failureJoinPoint = consumeJoinPoint("abc", boom);

        Throwable thrown = assertThrows(RuntimeException.class, () -> aspect.idempotentConsume(failureJoinPoint));
        assertSame(boom, thrown);
        assertEquals(UNIQUE_KEY, removedKeys.get(0));
    }

    private ProceedingJoinPoint consumeJoinPoint(String orderId, Throwable proceedError) throws Throwable {
        ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
        MethodSignature signature = mock(MethodSignature.class);
        Method method = DummyConsumer.class.getDeclaredMethod("onMessage", String.class);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getMethod()).thenReturn(method);
        when(joinPoint.getArgs()).thenReturn(new Object[]{orderId});
        if (proceedError != null) {
            when(joinPoint.proceed()).thenThrow(proceedError);
        } else {
            when(joinPoint.proceed()).thenReturn("done");
        }
        return joinPoint;
    }

    static class DummyConsumer {

        @IdempotentConsume(keyPrefix = "test:", key = "'order-' + #orderId", keyTimeout = 60L)
        public void onMessage(String orderId) {
        }
    }
}
