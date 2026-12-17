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
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.zhixing.framework.exception.ServiceException;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MQ 消费防重切面：Lua SET NX GET PX 原子抢消费权——拿不到且对方消费中则抛异常触发延迟重试，
 * 已消费直接跳过；业务成功置位 CONSUMED，失败删键交还消费权。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public final class IdempotentConsumeAspect {

    private final StringRedisTemplate stringRedisTemplate;

    private static final String LUA_SCRIPT = """
            local key = KEYS[1]
            local value = ARGV[1]
            local expire_time_ms = ARGV[2]
            return redis.call('SET', key, value, 'NX', 'GET', 'PX', expire_time_ms)
            """;

    private static final DefaultRedisScript<String> CONSUME_SCRIPT = new DefaultRedisScript<>(LUA_SCRIPT, String.class);

    @Around("@annotation(com.zhixing.framework.idempotent.IdempotentConsume)")
    public Object idempotentConsume(ProceedingJoinPoint joinPoint) throws Throwable {
        IdempotentConsume idempotentConsume = getIdempotentConsumeAnnotation(joinPoint);
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        String uniqueKey = idempotentConsume.keyPrefix()
                + SpELUtil.parseKey(idempotentConsume.key(), method, joinPoint.getArgs());
        long keyTimeout = idempotentConsume.keyTimeout();
        String consumeStatus = stringRedisTemplate.execute(
                CONSUME_SCRIPT,
                List.of(uniqueKey),
                IdempotentConsumeStatusEnum.CONSUMING.getCode(),
                String.valueOf(TimeUnit.SECONDS.toMillis(keyTimeout)));
        if (IdempotentConsumeStatusEnum.isError(consumeStatus)) {
            throw new ServiceException(String.format("消息消费者幂等异常，幂等标识：%s", uniqueKey));
        }
        if (IdempotentConsumeStatusEnum.CONSUMED.getCode().equals(consumeStatus)) {
            log.info("消息已消费过，跳过本次消费，幂等标识：{}", uniqueKey);
            return null;
        }
        try {
            Object result = joinPoint.proceed();
            stringRedisTemplate.opsForValue().set(uniqueKey,
                    IdempotentConsumeStatusEnum.CONSUMED.getCode(), keyTimeout, TimeUnit.SECONDS);
            return result;
        } catch (Throwable throwable) {
            stringRedisTemplate.delete(uniqueKey);
            throw throwable;
        }
    }

    public static IdempotentConsume getIdempotentConsumeAnnotation(ProceedingJoinPoint joinPoint) throws NoSuchMethodException {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        IdempotentConsume idempotentConsume = method.getAnnotation(IdempotentConsume.class);
        if (idempotentConsume == null) {
            throw new NoSuchMethodException("IdempotentConsume annotation not found on method: " + method.getName());
        }
        return idempotentConsume;
    }
}
