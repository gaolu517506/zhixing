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
import com.zhixing.framework.convention.GroundingChunk;
import org.apache.ibatis.type.BaseTypeHandler;
import org.apache.ibatis.type.JdbcType;
import org.postgresql.util.PGobject;

/**
 * List&lt;GroundingChunk&gt;（推荐追问 grounding 片段）↔ jsonb TypeHandler（Hutool JSONUtil 序列化）；
 * 复用 framework convention 预铺的 {@link GroundingChunk}；
 * 写入经 {@link PGobject} 显式 setType("jsonb")，读取侧空串/空白返回 null。
 */
public class GroundingChunkListTypeHandler extends BaseTypeHandler<List<GroundingChunk>> {

    @Override
    public void setNonNullParameter(PreparedStatement ps, int i, List<GroundingChunk> parameter, JdbcType jdbcType) throws SQLException {
        ps.setObject(i, toPgObject(JSONUtil.toJsonStr(parameter)));
    }

    @Override
    public List<GroundingChunk> getNullableResult(ResultSet rs, String columnName) throws SQLException {
        return parse(rs.getString(columnName));
    }

    @Override
    public List<GroundingChunk> getNullableResult(ResultSet rs, int columnIndex) throws SQLException {
        return parse(rs.getString(columnIndex));
    }

    @Override
    public List<GroundingChunk> getNullableResult(CallableStatement cs, int columnIndex) throws SQLException {
        return parse(cs.getString(columnIndex));
    }

    private PGobject toPgObject(String json) throws SQLException {
        PGobject pgObject = new PGobject();
        pgObject.setType("jsonb");
        pgObject.setValue(json);
        return pgObject;
    }

    private List<GroundingChunk> parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return JSONUtil.toList(JSONUtil.parseArray(value), GroundingChunk.class);
    }
}
