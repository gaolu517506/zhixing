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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.chat.OpenAIStyleSseParser.Chunk;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 六家供应商客户端对话单测（IA-2）：打桩 OkHttp Interceptor（pom 冻结不引 mockwebserver）——
 * 逐家验证 URL 拼接（config.md §5.1 端点逐字）、鉴权头形状、请求载荷形状、SSE 往返与收尾三规则、
 * 差异钩子（enable_thinking / top_k / thinking.type）。
 */
class ChatClientsTest {

    private static final String BASE = "https://stub.example.com";

    private static final String SSE_OK = String.join("\n",
            "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"思考\"}}]}",
            "",
            "data: {\"choices\":[{\"delta\":{\"content\":\"答案\"}}]}",
            "",
            "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}",
            "",
            "data: [DONE]",
            "");

    /**
     * 打桩客户端：拦截器记录请求并返回合成 200 SSE 响应（供应商对话链路端到端但不触网）。
     */
    private static OkHttpClient stubbing(List<Request> captured, String sseBody) {
        return stubbing(captured, chain -> okSse(chain, sseBody));
    }

    private static OkHttpClient stubbing(List<Request> captured,
            Function<Interceptor.Chain, Response> responder) {
        return new OkHttpClient.Builder().addInterceptor(chain -> {
            captured.add(chain.request());
            return responder.apply(chain);
        }).build();
    }

    private static Response okSse(Interceptor.Chain chain, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "text/event-stream")
                .body(ResponseBody.create(MediaType.parse("text/event-stream"), body))
                .build();
    }

    private static Response httpError(Interceptor.Chain chain, int code, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("Internal Server Error")
                .body(ResponseBody.create(MediaType.parse("application/json"), body))
                .build();
    }

    /**
     * 事件收集回调：流事件按到达序记录，收尾恰好其一断言的数据源。
     */
    private static final class RecordingCallback implements StreamCallback {

        private final List<Object> events = new ArrayList<>();

        @Override
        public void onOpen() {
            events.add("open");
        }

        @Override
        public void onChunk(Chunk chunk) {
            events.add(chunk);
        }

        @Override
        public void onComplete() {
            events.add("complete");
        }

        @Override
        public void onCancelled() {
            events.add("cancelled");
        }

        @Override
        public void onError(Throwable error) {
            events.add(error);
        }
    }

    private static ChatRequest testRequest() {
        return ChatRequest.builder()
                .messages(List.of(ChatMessage.system("你是知行"), ChatMessage.user("你好")))
                .temperature(0.7)
                .topP(0.9)
                .maxTokens(512)
                .build();
    }

    /**
     * 发起一次标准打桩流对话，返回事件序列。
     */
    private static List<Object> streamOnce(ChatClient client) {
        RecordingCallback callback = new RecordingCallback();
        client.stream(testRequest(), StreamCancellationHandles.create(), callback);
        return callback.events;
    }

    /**
     * 以自定义请求发起打桩流对话，返回事件序列。
     */
    private static List<Object> streamWith(ChatClient client, ChatRequest request) {
        RecordingCallback callback = new RecordingCallback();
        client.stream(request, StreamCancellationHandles.create(), callback);
        return callback.events;
    }

    private static JsonObject capturedPayload(Request request) throws IOException {
        Buffer buffer = new Buffer();
        assertNotNull(request.body(), "请求体不应为空");
        request.body().writeTo(buffer);
        return JsonParser.parseString(buffer.readUtf8()).getAsJsonObject();
    }

    private static Chunk chunkAt(List<Object> events, int index) {
        return (Chunk) events.get(index);
    }

    /**
     * 通用流往返断言：open → 思考增量 → 正文增量 → finish_reason 增量 → complete，恰好收尾一。
     */
    private static void assertFullRoundTrip(List<Object> events) {
        assertEquals("open", events.get(0));
        assertEquals("思考", chunkAt(events, 1).getThinkingDelta());
        assertEquals("答案", chunkAt(events, 2).getContentDelta());
        assertEquals("stop", chunkAt(events, 3).getFinishReason());
        assertEquals("complete", events.get(4));
        assertEquals(5, events.size(), "收尾三规则恰好其一，无多余事件");
    }

    private static void assertNoThinkingFields(JsonObject payload) {
        assertFalse(payload.has("enable_thinking"), "不支持的供应商不应出现 enable_thinking");
        assertFalse(payload.has("thinking"), "不支持的供应商不应出现 thinking");
        assertFalse(payload.has("top_k"), "不支持的供应商不应出现 top_k");
    }

    @Nested
    class BaiLian {

        private BaiLianChatClient client(List<Request> captured) {
            return new BaiLianChatClient(BASE, "bl-key", "qwen-plus-latest",
                    stubbing(captured, SSE_OK));
        }

        @Test
        void urlJoiningShouldFollowConfigContract() throws IOException {
            List<Request> captured = new ArrayList<>();
            assertFullRoundTrip(streamOnce(client(captured)));
            assertEquals(BASE + "/compatible-mode/v1/chat/completions",
                    captured.get(0).url().toString());
        }

        @Test
        void authAndAcceptHeadersShouldBeShaped() {
            List<Request> captured = new ArrayList<>();
            streamOnce(client(captured));
            assertEquals("Bearer bl-key", captured.get(0).header("Authorization"));
            assertEquals("text/event-stream", captured.get(0).header("Accept"));
        }

        @Test
        void payloadShouldCarryBaseShapeWithoutDifferencesWhenThinkingAbsent() throws IOException {
            List<Request> captured = new ArrayList<>();
            streamOnce(client(captured));
            JsonObject payload = capturedPayload(captured.get(0));
            assertEquals("qwen-plus-latest", payload.get("model").getAsString());
            assertTrue(payload.get("stream").getAsBoolean());
            assertEquals(2, payload.getAsJsonArray("messages").size());
            assertEquals("system", payload.getAsJsonArray("messages").get(0).getAsJsonObject().get("role").getAsString());
            assertEquals("你好", payload.getAsJsonArray("messages").get(1).getAsJsonObject().get("content").getAsString());
            assertEquals(0.7, payload.get("temperature").getAsDouble());
            assertEquals(0.9, payload.get("top_p").getAsDouble());
            assertEquals(512, payload.get("max_tokens").getAsInt());
            assertNoThinkingFields(payload);
        }

        @Test
        void thinkingShouldEnableEnableThinking() throws IOException {
            List<Request> captured = new ArrayList<>();
            BaiLianChatClient thinkingClient = new BaiLianChatClient(BASE, "bl-key", "qwen-plus-latest",
                    stubbing(captured, SSE_OK));
            thinkingClient.stream(
                    ChatRequest.builder().messages(List.of(ChatMessage.user("hi"))).thinking(true).build(),
                    StreamCancellationHandles.create(), new RecordingCallback());
            assertTrue(capturedPayload(captured.get(0)).get("enable_thinking").getAsBoolean());
            assertEquals("bailian", thinkingClient.provider());
            assertEquals("qwen-plus-latest", thinkingClient.model());
        }
    }

    @Nested
    class SiliconFlow {

        @Test
        void urlJoiningShouldFollowConfigContract() throws IOException {
            List<Request> captured = new ArrayList<>();
            SiliconFlowChatClient client = new SiliconFlowChatClient(BASE, "sf-key", "Qwen/Qwen3",
                    stubbing(captured, SSE_OK));
            assertFullRoundTrip(streamOnce(client));
            assertEquals(BASE + "/v1/chat/completions", captured.get(0).url().toString());
        }

        @Test
        void thinkingAndTopKShouldBeInjected() throws IOException {
            List<Request> captured = new ArrayList<>();
            SiliconFlowChatClient client = new SiliconFlowChatClient(BASE, "sf-key", "Qwen/Qwen3",
                    stubbing(captured, SSE_OK));
            streamWith(client, ChatRequest.builder()
                    .messages(List.of(ChatMessage.user("hi"))).thinking(true).topK(40).build());
            JsonObject payload = capturedPayload(captured.get(0));
            assertTrue(payload.get("enable_thinking").getAsBoolean());
            assertEquals(40, payload.get("top_k").getAsInt());
        }

        @Test
        void topKShouldBeAbsentWhenNull() throws IOException {
            List<Request> captured = new ArrayList<>();
            SiliconFlowChatClient client = new SiliconFlowChatClient(BASE, "sf-key", "Qwen/Qwen3",
                    stubbing(captured, SSE_OK));
            streamOnce(client);
            JsonObject payload = capturedPayload(captured.get(0));
            assertFalse(payload.has("top_k"));
            assertFalse(payload.has("enable_thinking"));
        }
    }

    @Nested
    class DeepSeek {

        @Test
        void urlJoiningShouldFollowConfigContract() throws IOException {
            List<Request> captured = new ArrayList<>();
            DeepSeekChatClient client = new DeepSeekChatClient(BASE, "ds-key", "deepseek-chat",
                    stubbing(captured, SSE_OK));
            assertFullRoundTrip(streamOnce(client));
            assertEquals(BASE + "/chat/completions", captured.get(0).url().toString());
        }

        @Test
        void thinkingFieldShouldNotLeakIntoPayload() throws IOException {
            List<Request> captured = new ArrayList<>();
            DeepSeekChatClient client = new DeepSeekChatClient(BASE, "ds-key", "deepseek-reasoner",
                    stubbing(captured, SSE_OK));
            streamWith(client, ChatRequest.builder()
                    .messages(List.of(ChatMessage.user("hi"))).thinking(true).build());
            assertNoThinkingFields(capturedPayload(captured.get(0)));
        }
    }

    @Nested
    class Zhipu {

        @Test
        void urlJoiningShouldFollowConfigContract() throws IOException {
            List<Request> captured = new ArrayList<>();
            ZhipuChatClient client = new ZhipuChatClient(BASE, "zp-key", "glm-4.7",
                    stubbing(captured, SSE_OK));
            assertFullRoundTrip(streamOnce(client));
            assertEquals(BASE + "/api/paas/v4/chat/completions", captured.get(0).url().toString());
        }

        @Test
        void thinkingShouldMapToThinkingTypeObject() throws IOException {
            List<Request> capturedEnabled = new ArrayList<>();
            ZhipuChatClient enabledClient = new ZhipuChatClient(BASE, "zp-key", "glm-4.7",
                    stubbing(capturedEnabled, SSE_OK));
            streamWith(enabledClient, ChatRequest.builder()
                    .messages(List.of(ChatMessage.user("hi"))).thinking(true).build());
            JsonObject enabledPayload = capturedPayload(capturedEnabled.get(0));
            assertEquals("enabled", enabledPayload.getAsJsonObject("thinking").get("type").getAsString());
            assertFalse(enabledPayload.has("enable_thinking"));

            List<Request> capturedDisabled = new ArrayList<>();
            ZhipuChatClient disabledClient = new ZhipuChatClient(BASE, "zp-key", "glm-4.7",
                    stubbing(capturedDisabled, SSE_OK));
            streamWith(disabledClient, ChatRequest.builder()
                    .messages(List.of(ChatMessage.user("hi"))).thinking(false).build());
            assertEquals("disabled",
                    capturedPayload(capturedDisabled.get(0)).getAsJsonObject("thinking").get("type").getAsString());
        }

        @Test
        void thinkingAbsentShouldNotEmitNode() throws IOException {
            List<Request> captured = new ArrayList<>();
            ZhipuChatClient client = new ZhipuChatClient(BASE, "zp-key", "glm-4.7",
                    stubbing(captured, SSE_OK));
            streamOnce(client);
            assertFalse(capturedPayload(captured.get(0)).has("thinking"));
        }
    }

    @Nested
    class AIHubMix {

        @Test
        void urlJoiningShouldUseOpenAiCompatibleGatewayPath() throws IOException {
            List<Request> captured = new ArrayList<>();
            AIHubMixChatClient client = new AIHubMixChatClient(BASE, "ah-key", "gpt-x",
                    stubbing(captured, SSE_OK));
            assertFullRoundTrip(streamOnce(client));
            assertEquals(BASE + "/v1/chat/completions", captured.get(0).url().toString());
            assertNoThinkingFields(capturedPayload(captured.get(0)));
        }
    }

    @Nested
    class Ollama {

        @Test
        void localEndpointShouldSkipAuthorizationHeader() throws IOException {
            List<Request> captured = new ArrayList<>();
            OllamaChatClient client = new OllamaChatClient("http://127.0.0.1:11434", "  ", "llama3",
                    stubbing(captured, SSE_OK));
            assertFullRoundTrip(streamOnce(client));
            assertEquals("http://127.0.0.1:11434/v1/chat/completions",
                    captured.get(0).url().toString());
            assertNull(captured.get(0).header("Authorization"), "无鉴权本地端点不应携带 Authorization");
            assertNoThinkingFields(capturedPayload(captured.get(0)));
        }
    }

    @Nested
    class CommonTailRules {

        @Test
        void httpErrorShouldTerminateAsOnError() throws IOException {
            List<Request> captured = new ArrayList<>();
            BaiLianChatClient client = new BaiLianChatClient(BASE, "bl-key", "qwen-plus-latest",
                    stubbing(captured, chain -> httpError(chain, 500, "{\"error\":\"boom\"}")));
            List<Object> events = streamOnce(client);
            assertEquals(1, events.size(), "失败路径不 open、仅一个收尾事件");
            RemoteException error = (RemoteException) events.get(0);
            assertTrue(error.getMessage().contains("HTTP 500"));
            assertTrue(error.getMessage().contains("boom"));
        }

        @Test
        void cancelledHandleShouldTerminateAsOnCancelledWithoutNetwork() {
            BaiLianChatClient client = new BaiLianChatClient(BASE, "bl-key", "qwen-plus-latest",
                    stubbing(new ArrayList<>(), SSE_OK));
            StreamCancellationHandle handle = StreamCancellationHandles.create();
            handle.cancel();
            RecordingCallback callback = new RecordingCallback();
            client.stream(testRequest(), handle, callback);
            assertEquals(List.of("cancelled"), callback.events, "已取消句柄：直接取消收尾、零网络请求");
        }

        @Test
        void sixClientsShouldExposeDistinctProviders() {
            assertEquals("bailian", new BaiLianChatClient(BASE, "k", "m").provider());
            assertEquals("siliconflow", new SiliconFlowChatClient(BASE, "k", "m").provider());
            assertEquals("deepseek", new DeepSeekChatClient(BASE, "k", "m").provider());
            assertEquals("zhipu", new ZhipuChatClient(BASE, "k", "m").provider());
            assertEquals("aihubmix", new AIHubMixChatClient(BASE, "k", "m").provider());
            assertEquals("ollama", new OllamaChatClient(BASE, "k", "m").provider());
        }
    }
}
