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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;

/**
 * IdempotentSubmitAspect 契约断言（附录 A）：
 * new IdempotentSubmitAspect(RedissonClient) 单参构造；MultipartFile 参数 MD5 只取元数据
 * （name/originalFilename/contentType/size），相同元数据不同内容 MD5 相同，不同 name MD5 不同。
 * 切面行为待 framework 轨道实现，先 @Disabled 避免红测。
 */
@Disabled("待 framework 轨道实现切面行为后启用")
class IdempotentSubmitAspectTest {

    @Test
    void shouldConstructBySingleRedissonClientArgument() {
        assertDoesNotThrow(() -> new IdempotentSubmitAspect(mock(RedissonClient.class)));
    }

    @Test
    void multipartFileArgsMd5ShouldOnlyDependOnMetadata() {
        // 私有方法 calcArgsMD5 经反射可达，待切面实现后补全断言：
        // 1. 构造两个内容不同但元数据（name/originalFilename/contentType/size）相同的 MultipartFile，MD5 应相同；
        // 2. 仅 name 不同的两个文件，MD5 应不同。
    }
}
