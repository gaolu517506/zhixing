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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.List;

import com.zhixing.framework.convention.GroundingChunk;
import com.zhixing.framework.convention.SourceRef;
import org.apache.ibatis.type.JdbcType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.postgresql.util.PGobject;

/**
 * 四个 jsonb TypeHandler 边界往返单测（纯内存，mock JDBC）：
 * 覆盖 null / 空串 / 空白 / 非法 JSON / 空数组 / 对象往返；
 * 写入断言 PGobject setType("jsonb")，读取断言空串与空白返回 null。
 */
class TypeHandlerTest {

    private static final String COLUMN = "json_col";

    private ResultSet resultSet;

    @BeforeEach
    void setUp() {
        resultSet = mock(ResultSet.class);
    }

    // ---------- JsonbTypeHandler：String ↔ jsonb ----------

    @Test
    @DisplayName("JsonbTypeHandler：读取 null 返回 null")
    void jsonbReadNullReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn(null);
        assertThat(new JsonbTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("JsonbTypeHandler：读取空串返回 null")
    void jsonbReadEmptyReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("");
        assertThat(new JsonbTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("JsonbTypeHandler：读取空白返回 null")
    void jsonbReadBlankReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("   ");
        assertThat(new JsonbTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("JsonbTypeHandler：合法 JSON 原样透传不解析")
    void jsonbReadPassThrough() throws Exception {
        String json = "{\"k\":\"v\",\"n\":1}";
        when(resultSet.getString(COLUMN)).thenReturn(json);
        assertThat(new JsonbTypeHandler().getResult(resultSet, COLUMN)).isEqualTo(json);
    }

    @Test
    @DisplayName("JsonbTypeHandler：写入经 PGobject 且 type=jsonb")
    void jsonbWriteViaPgobject() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        new JsonbTypeHandler().setNonNullParameter(ps, 1, "{\"a\":1}", JdbcType.OTHER);
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(ps).setObject(anyInt(), captor.capture());
        PGobject pgObject = (PGobject) captor.getValue();
        assertThat(pgObject.getType()).isEqualTo("jsonb");
        assertThat(pgObject.getValue()).isEqualTo("{\"a\":1}");
    }

    // ---------- StringListTypeHandler：List<String> ↔ jsonb ----------

    @Test
    @DisplayName("StringListTypeHandler：读取空串返回 null")
    void stringListReadEmptyReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("");
        assertThat(new StringListTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("StringListTypeHandler：读取空白返回 null")
    void stringListReadBlankReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn(" \t");
        assertThat(new StringListTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("StringListTypeHandler：非法 JSON 读取抛异常不静默")
    void stringListReadInvalidJsonThrows() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("not-json");
        assertThatThrownBy(() -> new StringListTypeHandler().getResult(resultSet, COLUMN))
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    @DisplayName("StringListTypeHandler：空数组 [] 往返为空列表")
    void stringListRoundTripEmptyArray() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("[]");
        assertThat(new StringListTypeHandler().getResult(resultSet, COLUMN)).isEmpty();
    }

    @Test
    @DisplayName("StringListTypeHandler：非空数组往返元素一致")
    void stringListRoundTripElements() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("[\"kb-a\",\"kb-b\"]");
        assertThat(new StringListTypeHandler().getResult(resultSet, COLUMN))
                .containsExactly("kb-a", "kb-b");
    }

    @Test
    @DisplayName("StringListTypeHandler：写入经 PGobject 且内容为 JSON 数组")
    void stringListWriteViaPgobject() throws Exception {
        PreparedStatement ps = mock(PreparedStatement.class);
        new StringListTypeHandler().setNonNullParameter(ps, 1, List.of("kb-a", "kb-b"), JdbcType.OTHER);
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(ps).setObject(anyInt(), captor.capture());
        PGobject pgObject = (PGobject) captor.getValue();
        assertThat(pgObject.getType()).isEqualTo("jsonb");
        assertThat(pgObject.getValue()).isEqualTo("[\"kb-a\",\"kb-b\"]");
    }

    // ---------- SourceRefListTypeHandler：List<SourceRef> ↔ jsonb ----------

    @Test
    @DisplayName("SourceRefListTypeHandler：读取空串返回 null")
    void sourceRefReadEmptyReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("");
        assertThat(new SourceRefListTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("SourceRefListTypeHandler：对象往返字段还原")
    void sourceRefRoundTripFields() throws Exception {
        String json = "[{\"index\":1,\"docId\":\"d1\",\"docName\":\"制度\",\"sourceType\":\"file\",\"fileType\":\"pdf\",\"url\":\"https://example/a\",\"excerpt\":\"片段\"}]";
        when(resultSet.getString(COLUMN)).thenReturn(json);
        List<SourceRef> refs = new SourceRefListTypeHandler().getResult(resultSet, COLUMN);
        assertThat(refs).hasSize(1);
        assertThat(refs.get(0).getIndex()).isEqualTo(1);
        assertThat(refs.get(0).getDocId()).isEqualTo("d1");
        assertThat(refs.get(0).getDocName()).isEqualTo("制度");
        assertThat(refs.get(0).getSourceType()).isEqualTo("file");
        assertThat(refs.get(0).getFileType()).isEqualTo("pdf");
        assertThat(refs.get(0).getUrl()).isEqualTo("https://example/a");
        assertThat(refs.get(0).getExcerpt()).isEqualTo("片段");
    }

    // ---------- GroundingChunkListTypeHandler：List<GroundingChunk> ↔ jsonb ----------

    @Test
    @DisplayName("GroundingChunkListTypeHandler：读取空白返回 null")
    void groundingChunkReadBlankReturnsNull() throws Exception {
        when(resultSet.getString(COLUMN)).thenReturn("  ");
        assertThat(new GroundingChunkListTypeHandler().getResult(resultSet, COLUMN)).isNull();
    }

    @Test
    @DisplayName("GroundingChunkListTypeHandler：对象往返字段还原")
    void groundingChunkRoundTripFields() throws Exception {
        String json = "[{\"docName\":\"制度文档\",\"text\":\"chunk 全文\"}]";
        when(resultSet.getString(COLUMN)).thenReturn(json);
        List<GroundingChunk> chunks = new GroundingChunkListTypeHandler().getResult(resultSet, COLUMN);
        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).getDocName()).isEqualTo("制度文档");
        assertThat(chunks.get(0).getText()).isEqualTo("chunk 全文");
    }

    // ---------- CallableStatement / 索引路径 ----------

    @Test
    @DisplayName("CallableStatement 索引路径：空串返回 null")
    void callableStatementBlankReturnsNull() throws Exception {
        CallableStatement cs = mock(CallableStatement.class);
        when(cs.getString(2)).thenReturn("");
        assertThat(new JsonbTypeHandler().getResult(cs, 2)).isNull();
    }

    @Test
    @DisplayName("ResultSet 索引路径：合法 JSON 透传")
    void resultSetByIndexPassThrough() throws Exception {
        when(resultSet.getString(3)).thenReturn("{\"ok\":true}");
        assertThat(new JsonbTypeHandler().getResult(resultSet, 3)).isEqualTo("{\"ok\":true}");
    }
}
