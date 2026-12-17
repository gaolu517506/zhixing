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

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * IdempotentSubmitAspect 契约断言（附录 A）：
 * new IdempotentSubmitAspect(RedissonClient) 单参构造；MultipartFile 参数 MD5 只取元数据
 * （name/originalFilename/contentType/size），相同元数据不同内容 MD5 相同，不同 name MD5 不同。
 */
class IdempotentSubmitAspectTest {

    @Test
    void shouldConstructBySingleRedissonClientArgument() {
        assertDoesNotThrow(() -> new IdempotentSubmitAspect(mock(RedissonClient.class)));
    }

    @Test
    void multipartFileArgsMd5ShouldOnlyDependOnMetadata() throws Exception {
        IdempotentSubmitAspect aspect = new IdempotentSubmitAspect(mock(RedissonClient.class));
        Method calcArgsMD5 = IdempotentSubmitAspect.class.getDeclaredMethod("calcArgsMD5", ProceedingJoinPoint.class);
        calcArgsMD5.setAccessible(true);

        byte[] firstContent = "first-upload-body".getBytes();
        byte[] secondContent = "second-upload-body-with-same-length!".getBytes();
        assertEquals(firstContent.length, secondContent.length);
        MockMultipartFile first = new MockMultipartFile("file", "a.txt", "text/plain", firstContent);
        MockMultipartFile sameMetadataDifferentContent = new MockMultipartFile("file", "a.txt", "text/plain", secondContent);
        MockMultipartFile differentName = new MockMultipartFile("upload", "a.txt", "text/plain", firstContent);

        ProceedingJoinPoint firstJoinPoint = mock(ProceedingJoinPoint.class);
        when(firstJoinPoint.getArgs()).thenReturn(new Object[]{first});
        ProceedingJoinPoint sameMetadataJoinPoint = mock(ProceedingJoinPoint.class);
        when(sameMetadataJoinPoint.getArgs()).thenReturn(new Object[]{sameMetadataDifferentContent});
        ProceedingJoinPoint differentNameJoinPoint = mock(ProceedingJoinPoint.class);
        when(differentNameJoinPoint.getArgs()).thenReturn(new Object[]{differentName});

        String firstMd5 = (String) calcArgsMD5.invoke(aspect, firstJoinPoint);
        String sameMetadataMd5 = (String) calcArgsMD5.invoke(aspect, sameMetadataJoinPoint);
        String differentNameMd5 = (String) calcArgsMD5.invoke(aspect, differentNameJoinPoint);

        // 内容不同但元数据（name/originalFilename/contentType/size）相同 → MD5 相同
        assertEquals(firstMd5, sameMetadataMd5);
        // 仅 name 不同 → MD5 不同
        assertNotEquals(firstMd5, differentNameMd5);
    }
}
