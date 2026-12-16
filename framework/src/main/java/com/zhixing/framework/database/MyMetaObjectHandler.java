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

package com.zhixing.framework.database;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;

import org.apache.ibatis.reflection.MetaObject;

/**
 * MyBatis-Plus 字段自动填充（签名层骨架，行为实现待 framework 轨道补全）：
 * 逻辑删除字段 deleted（Integer，0 未删）与审计字段 createTime/updateTime 的自动填充器；
 * Bean 由 DataBaseConfiguration#myMetaObjectHandler 注册。
 */
public class MyMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }

    @Override
    public void updateFill(MetaObject metaObject) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }
}
