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
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zhixing.framework.exception.RemoteException;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 图生文路由服务断言：多模态请求形状（text + image_url content 数组）+ 响应解析
 * （IA-4 票面点名：解析函数）。打桩 OkHttp Interceptor 不触网。
 */
class RoutingVlmServiceTest {

    private static final String BASE = "https://stub.example.com";

    private static final String OK_BODY =
            "{\"choices\":[{\"message\":{\"content\":\"图中是一张报销单截图，包含发票抬头与金额表格\"}}]}";

    @Test
    void describeShouldSendMultimodalContentArray() throws IOException {
        List<Request> captured = new ArrayList<>();
        OkHttpClient stub = new OkHttpClient.Builder().addInterceptor(chain -> {
            captured.add(chain.request());
            return response(chain, 200, OK_BODY);
        }).build();
        RoutingVlmService service = new RoutingVlmService(BASE, "bl-key",
                "/compatible-mode/v1/chat/completions", "qwen-vl-max", stub);

        String answer = service.describe("描述图片内容", "https://img.example.com/receipt.png");

        assertEquals("图中是一张报销单截图，包含发票抬头与金额表格", answer);
        Request request = captured.get(0);
        assertEquals("Bearer bl-key", request.header("Authorization"));
        JsonObject payload = payloadOf(request);
        assertEquals("qwen-vl-max", payload.get("model").getAsString());
        JsonArray content = payload.getAsJsonArray("messages").get(0).getAsJsonObject()
                .getAsJsonArray("content");
        assertEquals(2, content.size(), "多模态 content：text + image_url");
        assertEquals("text", content.get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("描述图片内容", content.get(0).getAsJsonObject().get("text").getAsString());
        assertEquals("image_url", content.get(1).getAsJsonObject().get("type").getAsString());
        assertEquals("https://img.example.com/receipt.png",
                content.get(1).getAsJsonObject().getAsJsonObject("image_url").get("url").getAsString());
    }

    @Test
    void httpErrorShouldThrowRemoteException() {
        OkHttpClient stub = new OkHttpClient.Builder().addInterceptor(chain ->
                response(chain, 429, "{\"error\":\"rate limited\"}")).build();
        RoutingVlmService service = new RoutingVlmService(BASE, "bl-key",
                "/compatible-mode/v1/chat/completions", "qwen-vl-max", stub);
        RemoteException error = assertThrows(RemoteException.class,
                () -> service.describe("描述", "https://img.example.com/a.png"));
        assertTrue(error.getMessage().contains("HTTP 429"));
    }

    @Test
    void extractTextShouldParseChoicesMessage() {
        assertEquals("回答文本", RoutingVlmService.extractText(
                "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"回答文本\"}}]}"));
    }

    @Test
    void extractTextShouldRejectMissingChoices() {
        assertThrows(RemoteException.class,
                () -> RoutingVlmService.extractText("{\"choices\":[]}"));
        assertThrows(RemoteException.class, () -> RoutingVlmService.extractText("not-json"));
    }

    @Test
    void extractTextShouldRejectBlankContent() {
        assertThrows(RemoteException.class,
                () -> RoutingVlmService.extractText("{\"choices\":[{\"message\":{\"content\":\"  \"}}]}"));
    }

    private static Response response(Interceptor.Chain chain, int code, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(code == 200 ? "OK" : "Error")
                .body(ResponseBody.create(MediaType.parse("application/json"), body))
                .build();
    }

    private static JsonObject payloadOf(Request request) throws IOException {
        Buffer buffer = new Buffer();
        request.body().writeTo(buffer);
        return com.google.gson.JsonParser.parseString(buffer.readUtf8()).getAsJsonObject();
    }
}
