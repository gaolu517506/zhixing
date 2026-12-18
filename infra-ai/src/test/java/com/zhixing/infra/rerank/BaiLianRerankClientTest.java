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
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.rerank.RerankClient.Result;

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
 * 百炼重排客户端断言：dashscope text-rerank 请求形状（input/parameters）+ 响应解析
 * （IA-4 票面点名：解析函数）。打桩 OkHttp Interceptor 不触网。
 */
class BaiLianRerankClientTest {

    private static final String BASE = "https://stub.example.com";

    private static final String OK_BODY =
            "{\"output\":{\"results\":[{\"index\":2,\"relevance_score\":0.95},"
                    + "{\"index\":0,\"relevance_score\":0.30}]}}";

    @Test
    void requestShapeShouldFollowDashscopeContract() throws IOException {
        List<Request> captured = new java.util.ArrayList<>();
        OkHttpClient stub = new OkHttpClient.Builder().addInterceptor(chain -> {
            captured.add(chain.request());
            return response(chain, 200, OK_BODY);
        }).build();
        BaiLianRerankClient client = new BaiLianRerankClient(BASE, "bl-key",
                BaiLianRerankClient.DEFAULT_RERANK_PATH, "qwen3-rerank", stub);
        List<Result> results = client.rerank("查询词", List.of("文档A", "文档B", "文档C"), 2);

        assertEquals(List.of(new Result(2, 0.95f), new Result(0, 0.30f)), results,
                "解析按供应商降序保留 index+score");
        Request request = captured.get(0);
        assertEquals(BASE + BaiLianRerankClient.DEFAULT_RERANK_PATH, request.url().toString());
        assertEquals("Bearer bl-key", request.header("Authorization"));

        JsonObject payload = payloadOf(request);
        assertEquals("qwen3-rerank", payload.get("model").getAsString());
        JsonObject input = payload.getAsJsonObject("input");
        assertEquals("查询词", input.get("query").getAsString());
        assertEquals(3, input.getAsJsonArray("documents").size());
        JsonObject parameters = payload.getAsJsonObject("parameters");
        assertEquals(2, parameters.get("top_n").getAsInt());
        assertEquals(false, parameters.get("return_documents").getAsBoolean());
    }

    @Test
    void httpErrorShouldThrowRemoteExceptionWithSnippet() {
        OkHttpClient stub = new OkHttpClient.Builder().addInterceptor(chain ->
                response(chain, 500, "{\"error\":\"boom\"}")).build();
        BaiLianRerankClient client = new BaiLianRerankClient(BASE, "bl-key",
                BaiLianRerankClient.DEFAULT_RERANK_PATH, "qwen3-rerank", stub);
        RemoteException error = assertThrows(RemoteException.class,
                () -> client.rerank("查询", List.of("文档"), 1));
        assertTrue(error.getMessage().contains("HTTP 500"));
    }

    @Test
    void parseShouldRejectMissingResults() {
        assertThrows(RemoteException.class,
                () -> BaiLianRerankClient.parseResults("{\"output\":{}}"));
    }

    @Test
    void parseShouldRejectMalformedJson() {
        assertThrows(RemoteException.class, () -> BaiLianRerankClient.parseResults("not-json"));
    }

    @Test
    void parseShouldAcceptEmptyResults() {
        JsonArray empty = new JsonArray();
        JsonObject output = new JsonObject();
        output.add("results", empty);
        JsonObject root = new JsonObject();
        root.add("output", output);
        List<Result> results = BaiLianRerankClient.parseResults(root.toString());
        assertEquals(0, results.size(), "空结果合法（无候选可排）");
    }

    private static Response response(Interceptor.Chain chain, int code, String body) {
        return new Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(code == 200 ? "OK" : "Internal Server Error")
                .body(ResponseBody.create(MediaType.parse("application/json"), body))
                .build();
    }

    private static JsonObject payloadOf(Request request) throws IOException {
        Buffer buffer = new Buffer();
        request.body().writeTo(buffer);
        return com.google.gson.JsonParser.parseString(buffer.readUtf8()).getAsJsonObject();
    }
}
