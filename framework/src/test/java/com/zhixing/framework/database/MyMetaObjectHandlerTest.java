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

import java.util.Date;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;

import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.MetaObject;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MyMetaObjectHandler 契约断言（framework-api.md §12.1）：
 * insertFill 严格填充三字段——createTime 与 updateTime 取同一时间值、deleted 填 0；
 * updateFill 仅更新 updateTime，不触碰 createTime/deleted。
 * MetaObject 经 Mockito 打桩，TableInfo 元数据由 initTableInfo 按 fill 注解注册（无数据库依赖）。
 */
class MyMetaObjectHandlerTest {

    private final MyMetaObjectHandler handler = new MyMetaObjectHandler();

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), FillEntity.class);
    }

    @Test
    void insertFillShouldFillSameCreateTimeUpdateTimeAndDeletedZero() {
        MetaObject metaObject = mock(MetaObject.class);
        when(metaObject.hasSetter(anyString())).thenReturn(true);
        when(metaObject.getOriginalObject()).thenReturn(new FillEntity());

        handler.insertFill(metaObject);

        ArgumentCaptor<Date> timeCaptor = ArgumentCaptor.forClass(Date.class);
        verify(metaObject).setValue(eq("createTime"), timeCaptor.capture());
        verify(metaObject).setValue(eq("updateTime"), timeCaptor.capture());
        verify(metaObject).setValue(eq("deleted"), eq(0));
        assertSame(timeCaptor.getAllValues().get(0), timeCaptor.getAllValues().get(1),
                "insert 时 createTime 与 updateTime 应取同一 Date 实例");
    }

    @Test
    void updateFillShouldOnlyUpdateTime() {
        MetaObject metaObject = mock(MetaObject.class);
        when(metaObject.hasSetter(anyString())).thenReturn(true);

        handler.updateFill(metaObject);

        verify(metaObject).setValue(eq("updateTime"), any(Date.class));
        verify(metaObject, never()).setValue(eq("createTime"), any());
        verify(metaObject, never()).setValue(eq("deleted"), any());
    }

    static class FillEntity {

        @TableField(fill = FieldFill.INSERT)
        private Date createTime;

        @TableField(fill = FieldFill.INSERT)
        private Date updateTime;

        @TableField(fill = FieldFill.INSERT)
        private Integer deleted;
    }
}
