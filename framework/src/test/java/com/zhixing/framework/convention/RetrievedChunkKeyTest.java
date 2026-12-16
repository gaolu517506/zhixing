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

package com.zhixing.framework.convention;

import cn.hutool.crypto.digest.DigestUtil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * RetrievedChunkKey 契约断言：of() 优先取 id；id 缺失/空白时对 text 取 sha256Hex；
 * id 与 text 均缺时为 sha256Hex("")。
 */
class RetrievedChunkKeyTest {

    @Test
    void ofShouldPreferIdWhenPresent() {
        RetrievedChunk chunk = RetrievedChunk.builder().id("doc-1").text("some text").build();
        assertEquals("doc-1", RetrievedChunkKey.of(chunk));
    }

    @Test
    void ofShouldHashTextWhenIdMissing() {
        RetrievedChunk chunk = RetrievedChunk.builder().text("some text").build();
        assertEquals(DigestUtil.sha256Hex("some text"), RetrievedChunkKey.of(chunk));
    }

    @Test
    void ofShouldHashTextWhenIdBlank() {
        RetrievedChunk chunk = RetrievedChunk.builder().id("   ").text("some text").build();
        assertEquals(DigestUtil.sha256Hex("some text"), RetrievedChunkKey.of(chunk));
    }

    @Test
    void ofShouldHashEmptyStringWhenIdAndTextBothMissing() {
        RetrievedChunk chunk = RetrievedChunk.builder().build();
        assertEquals(DigestUtil.sha256Hex(""), RetrievedChunkKey.of(chunk));
    }
}
