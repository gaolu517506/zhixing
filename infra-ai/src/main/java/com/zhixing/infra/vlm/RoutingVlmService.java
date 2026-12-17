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

package com.zhixing.infra.vlm;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonArray;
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
 * 图生文路由服务（config.md §5.7：候选 qwen-vl-max @ bailian，单候选默认直选）：
 * OpenAI 兼容 chat/completions 非流式调用，多模态 content 数组
 * （text 提示词 + image_url 图片）。vlm 候选当前仅一家，路由位为多候选降级预留
 * （IA-5 装配按候选表扩列表即可）。
 *
 * <p>不走 {@code ChatClient} 流式基座的原因：多模态 content 为数组形状，
 * 与文本会话的消息形状（纯文本 content）不同构。</p>
 */
public class RoutingVlmService implements VlmService {

    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final OkHttpClient httpClient;

    private final String baseUrl;

    private final String apiKey;

    private final String chatPath;

    private final String modelName;

    /**
     * @param baseUrl 供应商根地址（bailian：https://dashscope.aliyuncs.com）
     * @param apiKey API Key
     * @param chatPath OpenAI 兼容对话端点（bailian：/compatible-mode/v1/chat/completions）
     * @param model 视觉模型名（ai.vlm.candidates[].model，如 qwen-vl-max）
     */
    public RoutingVlmService(String baseUrl, String apiKey, String chatPath, String model) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.chatPath = chatPath;
        this.modelName = model;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(10L, TimeUnit.SECONDS)
                .callTimeout(120L, TimeUnit.SECONDS)
                .build();
    }

    public RoutingVlmService(String baseUrl, String apiKey, String chatPath, String model, OkHttpClient httpClient) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.chatPath = chatPath;
        this.modelName = model;
        this.httpClient = httpClient;
    }

    @Override
    public String describe(String prompt, String imageUrl) {
        JsonObject payload = new JsonObject();
        payload.addProperty("model", modelName);
        JsonArray messages = new JsonArray();
        JsonObject message = new JsonObject();
        message.addProperty("role", "user");
        JsonArray content = new JsonArray();
        JsonObject textPart = new JsonObject();
        textPart.addProperty("type", "text");
        textPart.addProperty("text", prompt);
        content.add(textPart);
        JsonObject imagePart = new JsonObject();
        imagePart.addProperty("type", "image_url");
        JsonObject imageUrlNode = new JsonObject();
        imageUrlNode.addProperty("url", imageUrl);
        imagePart.add("image_url", imageUrlNode);
        content.add(imagePart);
        message.add("content", content);
        messages.add(message);
        payload.add("messages", messages);

        Request request = new Request.Builder()
                .url(baseUrl + chatPath)
                .header("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                ResponseBody errorBody = response.body();
                throw new RemoteException("vlm HTTP " + response.code() + ": "
                        + (errorBody == null ? "" : snippet(errorBody)), BaseErrorCode.REMOTE_ERROR);
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new RemoteException("vlm empty body", BaseErrorCode.REMOTE_ERROR);
            }
            return extractText(body.string());
        } catch (IOException e) {
            throw new RemoteException("vlm io failure: " + e.getMessage(), e, BaseErrorCode.REMOTE_ERROR);
        }
    }

    /**
     * chat completion 文本抽取（纯函数，包私有供测试）：choices[0].message.content。
     *
     * @throws RemoteException 结构不符/非法 JSON
     */
    static String extractText(String responseBody) {
        try {
            JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
            JsonArray choices = root.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) {
                throw new RemoteException("vlm 响应缺少 choices", BaseErrorCode.REMOTE_ERROR);
            }
            String text = choices.get(0).getAsJsonObject()
                    .getAsJsonObject("message")
                    .get("content").getAsString();
            if (text == null || text.isBlank()) {
                throw new RemoteException("vlm 响应内容为空", BaseErrorCode.REMOTE_ERROR);
            }
            return text;
        } catch (RemoteException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new RemoteException("vlm 响应解析失败: " + e.getMessage(), e, BaseErrorCode.REMOTE_ERROR);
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
