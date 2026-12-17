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

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

import lombok.Getter;

/**
 * OpenAI 兼容 SSE 行解析器（纯函数）。
 *
 * <p>逐行解析供应商 SSE 流（{@code data: {...}} / {@code data: [DONE]}）为结构化增量。
 * 契约约束：<b>永不抛异常</b>——坏行、半包（TCP 分片截断的 JSON）、空行、注释行一律返回
 * {@link Chunk#EMPTY}，由上层读循环跳过；流式协议的容错性由本类单点保证。</p>
 *
 * <p>线程安全：全部方法无状态静态调用，可在任意线程并发使用。</p>
 */
public final class OpenAIStyleSseParser {

    /**
     * 终止标记原文（OpenAI 兼容协议收尾行）。
     */
    public static final String DONE_MARKER = "[DONE]";

    private OpenAIStyleSseParser() {
    }

    /**
     * 解析一行 SSE 原文为结构化增量。
     *
     * <p>行分类规则：{@code data:} 前缀行进入载荷解析（容忍无空格写法）；{@code event:}/{@code id:}/
     * {@code retry:} 行与空行、SSE 注释行（{@code :}开头）忽略；裸 {@code {} 行按 JSON 宽容解析；
     * 载荷为 {@code [DONE]} 时返回 {@link Chunk#DONE}。任何解析失败均返回 {@link Chunk#EMPTY}。</p>
     *
     * @param line SSE 原文行（可为 null）
     * @return 结构化增量，永不返回 null、永不抛异常
     */
    public static Chunk parseLine(String line) {
        try {
            if (line == null) {
                return Chunk.EMPTY;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith(":")) {
                // 空行（SSE 事件分隔）与注释行均无载荷语义
                return Chunk.EMPTY;
            }
            String payload;
            if (isPrefixedWith(trimmed, "data:")) {
                payload = trimmed.substring(5).trim();
            } else if (isPrefixedWith(trimmed, "event:")
                    || isPrefixedWith(trimmed, "id:")
                    || isPrefixedWith(trimmed, "retry:")) {
                // OpenAI 兼容流只用 data 行承载增量，其余字段行忽略
                return Chunk.EMPTY;
            } else if (trimmed.startsWith("{")) {
                // 宽容：个别供应商偶发省略 data: 前缀，裸 JSON 行同样尝试解析
                payload = trimmed;
            } else {
                return Chunk.EMPTY;
            }
            if (payload.isEmpty()) {
                return Chunk.EMPTY;
            }
            if (DONE_MARKER.equals(payload)) {
                return Chunk.DONE;
            }
            return parsePayload(payload);
        } catch (RuntimeException e) {
            // 契约：解析器永不抛异常——坏行/半包/结构不符一律降级为空增量
            return Chunk.EMPTY;
        }
    }

    private static boolean isPrefixedWith(String text, String prefix) {
        return text.regionMatches(true, 0, prefix, 0, prefix.length());
    }

    private static Chunk parsePayload(String payload) throws JsonSyntaxException {
        JsonElement rootElement = JsonParser.parseString(payload);
        if (!rootElement.isJsonObject()) {
            return Chunk.EMPTY;
        }
        JsonObject root = rootElement.getAsJsonObject();

        String contentDelta = null;
        String thinkingDelta = null;
        List<ToolCallDelta> toolCallDeltas = null;
        String finishReason = null;

        JsonArray choices = root.has("choices") && root.get("choices").isJsonArray()
                ? root.getAsJsonArray("choices")
                : null;
        if (choices != null && !choices.isEmpty()) {
            JsonObject choice = choices.get(0).getAsJsonObject();
            finishReason = asText(choice, "finish_reason");
            JsonObject delta = choice.has("delta") && choice.get("delta").isJsonObject()
                    ? choice.getAsJsonObject("delta")
                    : null;
            if (delta != null) {
                contentDelta = asText(delta, "content");
                // 深度思考增量：主流 OpenAI 兼容实现字段为 reasoning_content（qwen/deepseek），
                // 个别实现缩写为 reasoning，二者取先到
                thinkingDelta = delta.has("reasoning_content") ? asText(delta, "reasoning_content")
                        : (delta.has("reasoning") ? asText(delta, "reasoning") : null);
                toolCallDeltas = parseToolCallDeltas(delta);
            }
        }

        String usageJson = root.has("usage") && root.get("usage").isJsonObject()
                ? root.getAsJsonObject("usage").toString()
                : null;

        Chunk chunk = new Chunk(contentDelta, thinkingDelta, toolCallDeltas, finishReason, usageJson, false);
        return chunk.isEmpty() ? Chunk.EMPTY : chunk;
    }

    private static List<ToolCallDelta> parseToolCallDeltas(JsonObject delta) {
        if (!delta.has("tool_calls") || !delta.get("tool_calls").isJsonArray()) {
            return null;
        }
        JsonArray toolCalls = delta.getAsJsonArray("tool_calls");
        if (toolCalls.isEmpty()) {
            return null;
        }
        List<ToolCallDelta> result = new ArrayList<>(toolCalls.size());
        for (JsonElement element : toolCalls) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject toolCall = element.getAsJsonObject();
            Integer index = toolCall.has("index") && toolCall.get("index").isJsonPrimitive()
                    ? toolCall.get("index").getAsInt() : null;
            String id = asText(toolCall, "id");
            String name = null;
            String argumentsDelta = null;
            if (toolCall.has("function") && toolCall.get("function").isJsonObject()) {
                JsonObject function = toolCall.getAsJsonObject("function");
                name = asText(function, "name");
                argumentsDelta = asText(function, "arguments");
            }
            if (id == null && name == null && argumentsDelta == null && index == null) {
                continue;
            }
            result.add(new ToolCallDelta(index, id, name, argumentsDelta));
        }
        return result.isEmpty() ? null : result;
    }

    private static String asText(JsonObject object, String member) {
        if (!object.has(member) || object.get(member).isJsonNull() || !object.get(member).isJsonPrimitive()) {
            return null;
        }
        return object.get(member).getAsString();
    }

    /**
     * 一条 SSE 行解析出的结构化增量（不可变）。
     *
     * <p>{@link #EMPTY} 为全空占位（坏行/半包/无载荷行），读循环据此跳过；
     * {@link #DONE} 为 {@code [DONE]} 终止标记。</p>
     */
    @Getter
    public static final class Chunk {

        /**
         * 全空占位增量：坏行/半包/无载荷行的统一返回值。
         */
        public static final Chunk EMPTY = new Chunk(null, null, null, null, null, false);

        /**
         * {@code [DONE]} 终止标记增量。
         */
        public static final Chunk DONE = new Chunk(null, null, null, null, null, true);

        /**
         * 正文增量（delta.content），无则 null。
         */
        private final String contentDelta;

        /**
         * 深度思考增量（delta.reasoning_content），无则 null。
         */
        private final String thinkingDelta;

        /**
         * 工具调用增量分片（delta.tool_calls），无则 null；同一下标的多行分片由上层按序拼接。
         */
        private final List<ToolCallDelta> toolCallDeltas;

        /**
         * 结束原因（choices[0].finish_reason，末包出现），无则 null。
         */
        private final String finishReason;

        /**
         * 用量 JSON 原文（usage 节点，收尾包出现），无则 null。
         */
        private final String usageJson;

        /**
         * 是否为 [DONE] 终止标记。
         */
        private final boolean done;

        private Chunk(String contentDelta, String thinkingDelta, List<ToolCallDelta> toolCallDeltas,
                String finishReason, String usageJson, boolean done) {
            this.contentDelta = contentDelta;
            this.thinkingDelta = thinkingDelta;
            this.toolCallDeltas = toolCallDeltas;
            this.finishReason = finishReason;
            this.usageJson = usageJson;
            this.done = done;
        }

        /**
         * 是否无任何有效载荷（读循环跳过依据）。
         */
        public boolean isEmpty() {
            return !done
                    && contentDelta == null
                    && thinkingDelta == null
                    && (toolCallDeltas == null || toolCallDeltas.isEmpty())
                    && finishReason == null
                    && usageJson == null;
        }

        /**
         * 是否携带工具调用增量。
         */
        public boolean hasToolCallDeltas() {
            return toolCallDeltas != null && !toolCallDeltas.isEmpty();
        }
    }

    /**
     * 工具调用增量分片：流式 tool_call 按下标分片下发给期，同一下标各分片的
     * argumentsDelta 由上层按到达序拼接为完整 JSON 参数。
     */
    @Getter
    public static final class ToolCallDelta {

        /**
         * 工具调用槽位下标（同请求多工具并行流式时的拼接键）。
         */
        private final Integer index;

        /**
         * 调用 ID（首个分片下发，后续分片为 null）。
         */
        private final String id;

        /**
         * 工具函数名（首个分片下发，后续分片为 null）。
         */
        private final String name;

        /**
         * 参数 JSON 分片（按到达序拼接）。
         */
        private final String argumentsDelta;

        public ToolCallDelta(Integer index, String id, String name, String argumentsDelta) {
            this.index = index;
            this.id = id;
            this.name = name;
            this.argumentsDelta = argumentsDelta;
        }
    }
}
