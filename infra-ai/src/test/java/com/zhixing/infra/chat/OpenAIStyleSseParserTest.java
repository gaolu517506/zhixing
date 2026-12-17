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

package com.zhixing.infra.chat;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.zhixing.infra.chat.OpenAIStyleSseParser.Chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenAIStyleSseParser 契约断言：结构化增量正确性 + 纯函数永不抛异常
 * （坏行/半包/终止标记/tool_call 分片增量逐一覆盖）。
 */
class OpenAIStyleSseParserTest {

    @Test
    void contentDeltaShouldBeExtracted() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"index\":0,\"delta\":{\"role\":\"assistant\",\"content\":\"你\"}}]}");
        assertEquals("你", chunk.getContentDelta());
        assertFalse(chunk.isEmpty());
        assertFalse(chunk.isDone());
        assertNull(chunk.getThinkingDelta());
        assertFalse(chunk.hasToolCallDeltas());
    }

    @Test
    void dataPrefixWithoutSpaceShouldBeTolerated() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "data:{\"choices\":[{\"delta\":{\"content\":\"好\"}}]}");
        assertEquals("好", chunk.getContentDelta());
    }

    @Test
    void thinkingDeltaShouldBeExtractedFromReasoningContent() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"先想一步\"}}]}");
        assertEquals("先想一步", chunk.getThinkingDelta());
        assertNull(chunk.getContentDelta());
        assertFalse(chunk.isEmpty());
    }

    @Test
    void reasoningFallbackFieldShouldBeRecognized() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"delta\":{\"reasoning\":\"推理中\"}}]}");
        assertEquals("推理中", chunk.getThinkingDelta());
    }

    @Test
    void toolCallDeltaFirstSliceShouldCarryIdAndName() {
        Chunk chunk = OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"tool_calls\":["
                + "{\"index\":0,\"id\":\"call_abc\",\"type\":\"function\","
                + "\"function\":{\"name\":\"getWeather\",\"arguments\":\"{\\\"city\\\":\"}}]}," +
                "\"finish_reason\":null}]}");
        assertTrue(chunk.hasToolCallDeltas());
        List<OpenAIStyleSseParser.ToolCallDelta> deltas = chunk.getToolCallDeltas();
        assertEquals(1, deltas.size());
        assertEquals(0, deltas.get(0).getIndex());
        assertEquals("call_abc", deltas.get(0).getId());
        assertEquals("getWeather", deltas.get(0).getName());
        assertEquals("{\"city\":", deltas.get(0).getArgumentsDelta());
        assertNull(chunk.getContentDelta());
    }

    @Test
    void toolCallDeltaFollowUpSliceShouldCarryArgumentsOnly() {
        Chunk chunk = OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"tool_calls\":["
                + "{\"index\":0,\"function\":{\"arguments\":\"\\\"北京\\\"}\"}}]}}]}");
        assertTrue(chunk.hasToolCallDeltas());
        OpenAIStyleSseParser.ToolCallDelta delta = chunk.getToolCallDeltas().get(0);
        assertEquals(0, delta.getIndex());
        assertNull(delta.getId());
        assertNull(delta.getName());
        assertEquals("\"北京\"}", delta.getArgumentsDelta());
    }

    @Test
    void finishReasonShouldBeExtracted() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}");
        assertEquals("stop", chunk.getFinishReason());
        assertFalse(chunk.isEmpty());
    }

    @Test
    void usageOnlyChunkShouldCarryUsageJson() {
        Chunk chunk = OpenAIStyleSseParser.parseLine("data: {\"choices\":[],"
                + "\"usage\":{\"prompt_tokens\":10,\"completion_tokens\":5,\"total_tokens\":15}}");
        assertEquals("{\"prompt_tokens\":10,\"completion_tokens\":5,\"total_tokens\":15}",
                chunk.getUsageJson());
        assertFalse(chunk.isEmpty());
    }

    @Test
    void doneMarkerShouldBeRecognized() {
        Chunk chunk = OpenAIStyleSseParser.parseLine("data: [DONE]");
        assertTrue(chunk.isDone());
        assertFalse(chunk.isEmpty());
    }

    @Test
    void malformedLineShouldYieldEmptyWithoutThrowing() {
        // 坏行：非 JSON 文本
        Chunk bad = OpenAIStyleSseParser.parseLine("data: not-a-json");
        assertFalse(bad.isDone());
        assertTrue(bad.isEmpty());

        // 坏行：JSON 数值字面量（非对象）
        assertTrue(OpenAIStyleSseParser.parseLine("data: 12345").isEmpty());

        // 坏行：完全无关文本
        assertTrue(OpenAIStyleSseParser.parseLine("hello world").isEmpty());
    }

    @Test
    void truncatedHalfPacketShouldYieldEmptyWithoutThrowing() {
        // 半包：TCP 分片截断的 JSON（读循环按行拿到残片，纯函数降级为空增量）
        Chunk half = OpenAIStyleSseParser.parseLine("data: {\"choices\":[{\"delta\":{\"conte");
        assertFalse(half.isDone());
        assertTrue(half.isEmpty());

        assertTrue(OpenAIStyleSseParser.parseLine("data: {\"choices\":[")
                .isEmpty());
        assertTrue(OpenAIStyleSseParser.parseLine("data: {").isEmpty());
    }

    @Test
    void blankCommentAndEventLinesShouldBeIgnored() {
        // 空行（SSE 事件分隔）
        assertTrue(OpenAIStyleSseParser.parseLine("").isEmpty());
        assertTrue(OpenAIStyleSseParser.parseLine("   ").isEmpty());

        // SSE 注释行
        assertTrue(OpenAIStyleSseParser.parseLine(": keep-alive ping").isEmpty());

        // 非承载字段行
        assertTrue(OpenAIStyleSseParser.parseLine("event: delta").isEmpty());
        assertTrue(OpenAIStyleSseParser.parseLine("id: 42").isEmpty());
        assertTrue(OpenAIStyleSseParser.parseLine("retry: 3000").isEmpty());

        // null 输入
        assertTrue(OpenAIStyleSseParser.parseLine(null).isEmpty());

        // data 空载荷
        assertTrue(OpenAIStyleSseParser.parseLine("data:").isEmpty());
        assertTrue(OpenAIStyleSseParser.parseLine("data:  ").isEmpty());
    }

    @Test
    void bareJsonLineShouldBeParsedTolerantly() {
        Chunk chunk = OpenAIStyleSseParser.parseLine(
                "{\"choices\":[{\"delta\":{\"content\":\"裸行\"}}]}");
        assertEquals("裸行", chunk.getContentDelta());
    }

    @Test
    void mixedLineBatchShouldNeverThrowAndFilterNoise() {
        // 混合批：半包残片、坏行、正常增量、终止标记——纯函数全批不抛，噪声全滤
        Stream.of(
                "data: {\"choices\":[{\"delta\":{\"conte",
                "data: garbage",
                ": ping",
                "",
                "data: {\"choices\":[{\"delta\":{\"content\":\"A\"}}]}",
                "data: [DONE]").forEach(line -> {
                    Chunk chunk = OpenAIStyleSseParser.parseLine(line);
                    assertTrue(chunk.isDone() || chunk.isEmpty()
                            || chunk.getContentDelta() != null);
                });

        Chunk valid = OpenAIStyleSseParser.parseLine(
                "data: {\"choices\":[{\"delta\":{\"content\":\"A\"}}]}");
        assertEquals("A", valid.getContentDelta());
        assertTrue(OpenAIStyleSseParser.parseLine("data: [DONE]").isDone());
    }
}
