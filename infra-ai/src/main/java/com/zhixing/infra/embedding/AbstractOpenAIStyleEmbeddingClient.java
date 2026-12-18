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

package com.zhixing.infra.embedding;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;

import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * OpenAI 兼容嵌入客户端模板基类（模板方法模式）：POST /v1/embeddings 非流式调用 +
 * 响应解析（data[].embedding 按 index 归位）——子类只声明供应商标识与端点差异。
 *
 * <p>解析为纯函数：{@link #parseEmbeddings(String)} 结构不符/非法 JSON 抛
 * {@code RemoteException}（与 SSE 解析器的永不抛语义相反——嵌入调用失败由路由层降级承担）。</p>
 */
@Slf4j
public abstract class AbstractOpenAIStyleEmbeddingClient implements EmbeddingClient {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    /**
     * 嵌入调用超时（短平快批量调用，无流式长连接语义）。
     */
    private static final long CALL_TIMEOUT_SECONDS = 60L;

    private static final String BEARER_PREFIX = "Bearer ";

    private static final int ERROR_BODY_SNIPPET_LIMIT = 200;

    protected final String baseUrl;

    protected final String apiKey;

    /**
     * OpenAI 兼容嵌入端点路径（如 /v1/embeddings）。
     */
    protected final String embeddingsPath;

    private final String modelName;

    private final int dimension;

    private final OkHttpClient httpClient;

    /**
     * @param baseUrl 供应商根地址（末尾不带斜杠）
     * @param apiKey API Key（空白不携带 Authorization——ollama 本地端点）
     * @param embeddingsPath 嵌入端点路径（以 / 开头）
     * @param model 嵌入模型名（candidates[].model）
     * @param dimension 候选声明维度（candidates[].dimension，契约钉死 1536）
     */
    protected AbstractOpenAIStyleEmbeddingClient(String baseUrl, String apiKey, String embeddingsPath,
            String model, int dimension) {
        this(baseUrl, apiKey, embeddingsPath, model, dimension, defaultHttpClient());
    }

    protected AbstractOpenAIStyleEmbeddingClient(String baseUrl, String apiKey, String embeddingsPath,
            String model, int dimension, OkHttpClient httpClient) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.embeddingsPath = embeddingsPath;
        this.modelName = model;
        this.dimension = dimension;
        this.httpClient = httpClient;
    }

    private static OkHttpClient defaultHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(10L, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build();
    }

    @Override
    public final int dimension() {
        return dimension;
    }

    @Override
    public final String model() {
        return modelName;
    }

    @Override
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            throw new IllegalArgumentException("嵌入文本列表不能为空");
        }
        JsonObject payload = new JsonObject();
        payload.addProperty("model", modelName);
        JsonArray input = new JsonArray();
        texts.forEach(input::add);
        payload.add("input", input);
        if (dimension > 0) {
            payload.addProperty("dimensions", dimension);
        }

        Request.Builder builder = new Request.Builder()
                .url(baseUrl + embeddingsPath)
                .post(RequestBody.create(payload.toString(), JSON));
        if (apiKey != null && !apiKey.isBlank()) {
            builder.header("Authorization", BEARER_PREFIX + apiKey);
        }
        try (Response response = httpClient.newCall(builder.build()).execute()) {
            if (!response.isSuccessful()) {
                throw new RemoteException(provider() + " embedding HTTP " + response.code()
                        + ": " + errorSnippet(response.body()), BaseErrorCode.REMOTE_ERROR);
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new RemoteException(provider() + " embedding empty body", BaseErrorCode.REMOTE_ERROR);
            }
            return parseEmbeddings(body.string());
        } catch (IOException e) {
            throw new RemoteException(provider() + " embedding io failure: " + e.getMessage(), e,
                    BaseErrorCode.REMOTE_ERROR);
        }
    }

    /**
     * 响应解析（纯函数，包私有供测试）：data[].embedding 按 index 归位，输出顺序与入参一致。
     *
     * @throws RemoteException 结构不符/非法 JSON/向量空
     */
    static List<float[]> parseEmbeddings(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
            if (!root.has("data") || !root.get("data").isJsonArray()) {
                throw new RemoteException("embedding 响应缺少 data 数组", BaseErrorCode.REMOTE_ERROR);
            }
            JsonArray data = root.getAsJsonArray("data");
            if (data.isEmpty()) {
                throw new RemoteException("embedding 响应 data 为空", BaseErrorCode.REMOTE_ERROR);
            }
            List<float[]> result = new ArrayList<>(data.size());
            for (JsonElement element : data) {
                JsonObject item = element.getAsJsonObject();
                JsonArray vector = item.getAsJsonArray("embedding");
                if (vector == null || vector.isEmpty()) {
                    throw new RemoteException("embedding 响应项缺少向量", BaseErrorCode.REMOTE_ERROR);
                }
                float[] values = new float[vector.size()];
                for (int i = 0; i < vector.size(); i++) {
                    values[i] = vector.get(i).getAsFloat();
                }
                result.add(values);
            }
            return result;
        } catch (RemoteException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new RemoteException("embedding 响应解析失败: " + e.getMessage(), e, BaseErrorCode.REMOTE_ERROR);
        }
    }

    private static String errorSnippet(ResponseBody body) {
        if (body == null) {
            return "";
        }
        try {
            String text = body.string();
            return text.length() <= ERROR_BODY_SNIPPET_LIMIT ? text
                    : text.substring(0, ERROR_BODY_SNIPPET_LIMIT) + "...";
        } catch (IOException e) {
            return "";
        }
    }
}
