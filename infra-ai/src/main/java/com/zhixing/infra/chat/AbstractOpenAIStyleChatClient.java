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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zhixing.framework.convention.ChatMessage;
import com.zhixing.framework.convention.ChatRequest;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;

import lombok.extern.slf4j.Slf4j;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * OpenAI 兼容对话客户端模板基类（模板方法模式）：封装 OkHttp POST + SSE 逐行读取 + 收尾三规则，
 * 子类只声明供应商标识与端点差异（{@link #provider()} / 端点路径 / {@link #customizePayload(JsonObject, ChatRequest)}）。
 *
 * <p>读循环：逐行读取响应体 → {@link OpenAIStyleSseParser#parseLine(String)} 纯函数解析
 * （坏行/半包单点容错）→ 有效增量回调；取消经 {@link StreamCancellationHandle#onCancel(Runnable)}
 * 挂接 {@code call.cancel()}，阻塞读即时打断。
 * <b>收尾三规则</b>（{@link StreamCallback} 恰好其一）：①读到 {@code [DONE]} 或 EOF → onComplete；
 * ②取消（含取消引发的 IO 打断）→ onCancelled；③HTTP 非 2xx / IO 故障 / 回调链异常 → onError。
 * 连接资源在 finally 中释放，任何路径不泄漏。</p>
 */
@Slf4j
public abstract class AbstractOpenAIStyleChatClient implements ChatClient {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private static final String EVENT_STREAM = "text/event-stream";

    /**
     * SSE 流读超时：与 SSE 连接超时默认 300000ms 对齐（sse-protocol.md §7 第 7 条）。
     */
    private static final long READ_TIMEOUT_SECONDS = 300L;

    private static final String BEARER_PREFIX = "Bearer ";

    /**
     * 错误响应体进日志/异常消息的最大长度（防超大错误页刷屏）。
     */
    private static final int ERROR_BODY_SNIPPET_LENGTH = 200;

    protected final String baseUrl;

    protected final String apiKey;

    /**
     * OpenAI 兼容对话端点路径（如 /compatible-mode/v1/chat/completions）。
     */
    protected final String chatPath;

    protected final OkHttpClient httpClient;

    private final Gson gson = new Gson();

    /**
     * @param baseUrl 供应商根地址（如 https://dashscope.aliyuncs.com，末尾不带斜杠）
     * @param apiKey API Key（为空白时不携带 Authorization 头——如 ollama 本地端点）
     * @param chatPath OpenAI 兼容对话端点路径（以 / 开头）
     */
    protected AbstractOpenAIStyleChatClient(String baseUrl, String apiKey, String chatPath) {
        this(baseUrl, apiKey, chatPath, defaultHttpClient());
    }

    /**
     * @param httpClient 外部注入的共享 HTTP 客户端（路由层统一连接池/超时治理时使用）
     */
    protected AbstractOpenAIStyleChatClient(String baseUrl, String apiKey, String chatPath, OkHttpClient httpClient) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.chatPath = chatPath;
        this.httpClient = httpClient;
    }

    private static OkHttpClient defaultHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(10L, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .writeTimeout(30L, TimeUnit.SECONDS)
                .build();
    }

    /**
     * 模板方法：发起流式对话并保证收尾三规则恰好其一。
     */
    @Override
    public void stream(ChatRequest request, StreamCancellationHandle handle, StreamCallback callback) {
        if (handle.isCancelled()) {
            callback.onCancelled();
            return;
        }
        AtomicBoolean settled = new AtomicBoolean(false);
        Call call = httpClient.newCall(buildHttpRequest(request));
        // 取消挂接：cancel() 即时打断阻塞读，读循环感知后按取消语义收尾
        handle.onCancel(call::cancel);
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) {
                String snippet = errorSnippet(response.body());
                settle(settled, callback, () -> callback.onError(new RemoteException(
                        provider() + " HTTP " + response.code() + ": " + snippet,
                        BaseErrorCode.REMOTE_ERROR)));
                return;
            }
            callback.onOpen();
            readStream(response, handle, callback, settled);
        } catch (IOException e) {
            // 读循环被 call.cancel() 打断 / 网络故障：按取消态区分收尾规则②与③
            if (handle.isCancelled()) {
                settle(settled, callback, callback::onCancelled);
            } else {
                log.warn("[{}] stream io failure, model={}", provider(), model(), e);
                settle(settled, callback, () -> callback.onError(new RemoteException(
                        provider() + " stream io failure: " + e.getMessage(), e,
                        BaseErrorCode.REMOTE_ERROR)));
            }
        } catch (RuntimeException e) {
            // 回调链异常等运行时故障：同样收敛到收尾规则③，不留悬挂流
            log.warn("[{}] stream runtime failure, model={}", provider(), model(), e);
            settle(settled, callback, () -> callback.onError(new RemoteException(
                    provider() + " stream failure: " + e.getMessage(), e,
                    BaseErrorCode.REMOTE_ERROR)));
        }
    }

    private void readStream(Response response, StreamCancellationHandle handle, StreamCallback callback,
            AtomicBoolean settled) throws IOException {
        ResponseBody body = response.body();
        if (body == null) {
            settle(settled, callback, () -> callback.onError(new RemoteException(
                    provider() + " empty response body", BaseErrorCode.REMOTE_ERROR)));
            return;
        }
        try (var source = body.source()) {
            String line;
            while (!handle.isCancelled() && (line = source.readUtf8Line()) != null) {
                OpenAIStyleSseParser.Chunk chunk = OpenAIStyleSseParser.parseLine(line);
                if (chunk.isDone()) {
                    break; // 终止标记：break 出读循环，与 EOF 同走统一收尾判定（规则①）
                }
                if (!chunk.isEmpty()) {
                    callback.onChunk(chunk);
                }
            }
        }
        // 收尾判定：读循环退出时取消态优先（规则②），否则流正常读完（规则①）
        if (handle.isCancelled()) {
            settle(settled, callback, callback::onCancelled);
        } else {
            settle(settled, callback, callback::onComplete);
        }
    }

    /**
     * 收尾恰好一次守卫：首个收尾动作生效，重复收尾静默忽略。
     */
    private void settle(AtomicBoolean settled, StreamCallback callback, Runnable tail) {
        if (!settled.compareAndSet(false, true)) {
            return;
        }
        try {
            tail.run();
        } catch (RuntimeException e) {
            log.warn("[{}] stream tail callback failure", provider(), e);
        }
    }

    private Request buildHttpRequest(ChatRequest request) {
        RequestBody requestBody = RequestBody.create(gson.toJson(buildPayload(request)), JSON);
        Request.Builder builder = new Request.Builder()
                .url(baseUrl + chatPath)
                .header("Accept", EVENT_STREAM)
                .post(requestBody);
        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("Authorization", BEARER_PREFIX + apiKey);
        }
        return builder.build();
    }

    /**
     * OpenAI 兼容请求载荷：model/messages/stream 基座 + 非空采样参数；
     * 供应商差异（thinking 开关、top_k 等私有字段）经 {@link #customizePayload} 钩子注入。
     */
    private JsonObject buildPayload(ChatRequest request) {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", model());
        payload.addProperty("stream", true);
        JsonArray messages = new JsonArray();
        for (ChatMessage message : request.getMessages()) {
            JsonObject item = new JsonObject();
            item.addProperty("role", message.getRole().name().toLowerCase());
            item.addProperty("content", message.getContent());
            messages.add(item);
        }
        payload.add("messages", messages);
        if (request.getTemperature() != null) {
            payload.addProperty("temperature", request.getTemperature());
        }
        if (request.getTopP() != null) {
            payload.addProperty("top_p", request.getTopP());
        }
        if (request.getMaxTokens() != null) {
            payload.addProperty("max_tokens", request.getMaxTokens());
        }
        customizePayload(payload, request);
        return payload;
    }

    /**
     * 供应商私有字段差异钩子（默认无差异；thinking 开关、top_k、enable_thinking 等由具体客户端按需覆写）。
     */
    protected void customizePayload(JsonObject payload, ChatRequest request) {
        // 子类差异点：默认 OpenAI 兼容基座载荷已够用
    }

    private String errorSnippet(ResponseBody body) {
        if (body == null) {
            return "";
        }
        try {
            String text = body.string();
            return text.length() <= ERROR_BODY_SNIPPET_LENGTH ? text
                    : text.substring(0, ERROR_BODY_SNIPPET_LENGTH) + "...";
        } catch (IOException e) {
            return "";
        }
    }
}
