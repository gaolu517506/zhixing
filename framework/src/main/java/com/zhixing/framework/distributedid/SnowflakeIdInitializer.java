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

import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import jakarta.annotation.PostConstruct;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.List;

/**
 * 分布式 Snowflake 初始化器：
 * 启动时经 Redis Lua（lua/snowflake_init.lua）原子分配 workerId/datacenterId，
 * 写入 Hutool 单例容器供 {@link cn.hutool.core.util.IdUtil#getSnowflakeNextId()} 使用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SnowflakeIdInitializer {

    private final StringRedisTemplate stringRedisTemplate;

    @SuppressWarnings({"rawtypes", "unchecked"})
    @PostConstruct
    public void init() {
        try {
            DefaultRedisScript<List> redisScript = new DefaultRedisScript<>();
            redisScript.setScriptSource(new ResourceScriptSource(new ClassPathResource("lua/snowflake_init.lua")));
            redisScript.setResultType(List.class);

            List<Long> result = (List<Long>) stringRedisTemplate.execute(redisScript, Collections.emptyList());

            if (CollectionUtils.isEmpty(result) || result.size() != 2) {
                throw new RuntimeException("从Redis获取WorkerId和DataCenterId失败");
            }
            long workerId = result.get(0);
            long datacenterId = result.get(1);
            Singleton.put(new Snowflake(workerId, datacenterId));
            log.info("分布式 Snowflake 初始化完成：workerId={}，datacenterId={}", workerId, datacenterId);
        } catch (Exception e) {
            throw new RuntimeException("分布式Snowflake初始化失败", e);
        }
    }
}
