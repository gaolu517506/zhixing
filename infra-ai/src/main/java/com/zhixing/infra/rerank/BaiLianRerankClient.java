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

package com.zhixing.infra.rerank;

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

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 阿里云百炼重排客户端（qwen3-rerank，config.md §5.6 priority 1）：dashscope 原生
 * text-rerank 端点（非 OpenAI 兼容形状）——请求 {@code input:{query, documents}} +
 * {@code parameters:{top_n}}，响应 {@code output.results[].{index, relevance_score}}。
 */
public class BaiLianRerankClient implements RerankClient {

    /**
     * 供应商标识（ai.providers 配置键）。
     */
    public static final String PROVIDER = "bailian";

    /**
     * 重排端点（config.md §5.1 bailian.endpoints.rerank）。
     */
    public static final String DEFAULT_RERANK_PATH = "/api/v1/services/rerank/text-rerank/text-rerank";

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final String baseUrl;

    private final String apiKey;

    private final String rerankPath;

    private final String modelName;

    private final OkHttpClient httpClient;

    public BaiLianRerankClient(String baseUrl, String apiKey, String model) {
        this(baseUrl, apiKey, DEFAULT_RERANK_PATH, model, defaultHttpClient());
    }

    public BaiLianRerankClient(String baseUrl, String apiKey, String rerankPath, String model,
            OkHttpClient httpClient) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.rerankPath = rerankPath;
        this.modelName = model;
        this.httpClient = httpClient;
    }

    private static OkHttpClient defaultHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(10L, TimeUnit.SECONDS)
                .callTimeout(60L, TimeUnit.SECONDS)
                .build();
    }

    @Override
    public String provider() {
        return PROVIDER;
    }

    @Override
    public List<Result> rerank(String query, List<String> documents, int topN) {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", modelName);
        JsonObject input = new JsonObject();
        input.addProperty("query", query);
        JsonArray documentArray = new JsonArray();
        documents.forEach(documentArray::add);
        input.add("documents", documentArray);
        payload.add("input", input);
        JsonObject parameters = new JsonObject();
        parameters.addProperty("top_n", topN);
        parameters.addProperty("return_documents", false);
        payload.add("parameters", parameters);

        Request request = new Request.Builder()
                .url(baseUrl + rerankPath)
                .header("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                ResponseBody errorBody = response.body();
                throw new RemoteException(PROVIDER + " rerank HTTP " + response.code()
                        + ": " + (errorBody == null ? "" : snippet(errorBody)), BaseErrorCode.REMOTE_ERROR);
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new RemoteException(PROVIDER + " rerank empty body", BaseErrorCode.REMOTE_ERROR);
            }
            return parseResults(body.string());
        } catch (IOException e) {
            throw new RemoteException(PROVIDER + " rerank io failure: " + e.getMessage(), e,
                    BaseErrorCode.REMOTE_ERROR);
        }
    }

    /**
     * 响应解析（纯函数，包私有供测试）：output.results[] 按 relevance_score 降序（供应商保证）。
     *
     * @throws RemoteException 结构不符/非法 JSON
     */
    static List<Result> parseResults(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
            JsonObject output = root.getAsJsonObject("output");
            if (output == null || !output.has("results") || !output.get("results").isJsonArray()) {
                throw new RemoteException("rerank 响应缺少 output.results 数组", BaseErrorCode.REMOTE_ERROR);
            }
            List<Result> results = new ArrayList<>();
            for (JsonElement element : output.getAsJsonArray("results")) {
                JsonObject item = element.getAsJsonObject();
                results.add(new Result(item.get("index").getAsInt(),
                        item.get("relevance_score").getAsFloat()));
            }
            return results;
        } catch (RemoteException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new RemoteException("rerank 响应解析失败: " + e.getMessage(), e, BaseErrorCode.REMOTE_ERROR);
        }
    }

    private static String snippet(ResponseBody body) {
        try {
            String text = body.string();
            return text.length() <= 200 ? text : text.substring(0, 200) + "...";
        } catch (IOException e) {
            return "";
        }
    }
}
