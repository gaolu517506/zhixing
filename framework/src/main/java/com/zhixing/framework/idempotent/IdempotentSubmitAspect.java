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
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;

import cn.hutool.crypto.digest.DigestUtil;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.zhixing.framework.context.UserContext;
import com.zhixing.framework.exception.ClientException;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;

import lombok.RequiredArgsConstructor;

/**
 * 表单防重切面：注解指定 SpEL key 优先，默认按 请求路径 + 当前用户 + 参数 MD5 兜底；
 * Redisson tryLock 抢锁失败抛 {@link ClientException} 拒绝重复提交，evalEnabled 打开时整体短路。
 */
@Aspect
@Component
@RequiredArgsConstructor
public final class IdempotentSubmitAspect {

    private final RedissonClient redissonClient;

    private final Gson gson = new GsonBuilder()
            .registerTypeHierarchyAdapter(MultipartFile.class, new JsonSerializer<MultipartFile>() {
                @Override
                public JsonElement serialize(MultipartFile src, Type typeOfSrc, JsonSerializationContext context) {
                    JsonObject jsonObject = new JsonObject();
                    jsonObject.addProperty("name", src.getName());
                    jsonObject.addProperty("originalFilename", src.getOriginalFilename());
                    jsonObject.addProperty("contentType", src.getContentType());
                    jsonObject.addProperty("size", src.getSize());
                    return jsonObject;
                }
            })
            .create();

    @Value("${zhixing.eval.enabled:false}")
    private boolean evalEnabled;

    @Around("@annotation(com.zhixing.framework.idempotent.IdempotentSubmit)")
    public Object idempotentSubmit(ProceedingJoinPoint joinPoint) throws Throwable {
        if (evalEnabled) {
            return joinPoint.proceed();
        }
        IdempotentSubmit idempotentSubmit = getIdempotentSubmitAnnotation(joinPoint);
        String lockKey = buildLockKey(joinPoint, idempotentSubmit);
        RLock lock = redissonClient.getLock(lockKey);
        if (!lock.tryLock()) {
            throw new ClientException(idempotentSubmit.message());
        }
        try {
            return joinPoint.proceed();
        } finally {
            lock.unlock();
        }
    }

    public static IdempotentSubmit getIdempotentSubmitAnnotation(ProceedingJoinPoint joinPoint) throws NoSuchMethodException {
        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
        IdempotentSubmit idempotentSubmit = method.getAnnotation(IdempotentSubmit.class);
        if (idempotentSubmit == null) {
            throw new NoSuchMethodException("IdempotentSubmit annotation not found on method: " + method.getName());
        }
        return idempotentSubmit;
    }

    private String getServletPath() {
        ServletRequestAttributes requestAttributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return requestAttributes.getRequest().getServletPath();
    }

    private String getCurrentUserId() {
        return UserContext.getUserId();
    }

    private String calcArgsMD5(ProceedingJoinPoint joinPoint) {
        return DigestUtil.md5Hex(gson.toJson(joinPoint.getArgs()).getBytes(StandardCharsets.UTF_8));
    }

    private String buildLockKey(ProceedingJoinPoint joinPoint, IdempotentSubmit idempotentSubmit) {
        String spelKey = idempotentSubmit.key();
        if (StringUtils.hasText(spelKey)) {
            Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();
            Object spelKeyValue = SpELUtil.parseKey(spelKey, method, joinPoint.getArgs());
            return String.format("idempotent-submit:key:%s", spelKeyValue);
        }
        return String.format("idempotent-submit:path:%s:currentUserId:%s:md5:%s",
                getServletPath(), getCurrentUserId(), calcArgsMD5(joinPoint));
    }
}
