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

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;

import org.springframework.stereotype.Component;

/**
 * MyBatis-Plus 自定义 ID 生成器（签名层骨架，行为实现待 framework 轨道补全）：
 * 以 Hutool 全局 Snowflake 替换 MyBatis-Plus 默认 ID 策略。
 */
@Component
public class CustomIdentifierGenerator implements IdentifierGenerator {

    @Override
    public Number nextId(Object entity) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }

    @Override
    public String nextUUID(Object entity) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }
}
