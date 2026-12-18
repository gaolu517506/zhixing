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

package com.zhixing.knowledge.dao.handler;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

import cn.hutool.json.JSONUtil;
import com.zhixing.framework.convention.SourceRef;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.postgresql.util.PGobject;

/**
 * List&lt;SourceRef&gt;（回答来源，文档级引用）↔ jsonb TypeHandler（Hutool JSONUtil 序列化）；
 * 复用 framework convention 预铺的 {@link SourceRef}；
 * 写入经 {@link PGobject} 显式 setType("jsonb")，读取侧空串/空白返回 null。
 */
public class SourceRefListTypeHandler extends BaseTypeHandler<List<SourceRef>> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<SourceRef> parameter, JdbcType jdbcType) throws SQLException {
        ps.setObject(i, toPgObject(JSONUtil.toJsonStr(parameter)));
    }

    @Override
    public List<SourceRef> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public List<SourceRef> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public List<SourceRef> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    private PGobject toPgObject(String json) throws SQLException {
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue(json);
        return pgObject;
    }

    private List<SourceRef> parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return JSONUtil.toList(JSONUtil.parseArray(value), SourceRef.class);
    }
}
