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

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.zhixing.framework.exception.RemoteException;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenAI 兼容嵌入客户端断言（IA-4 票面点名：解析函数 + ST-5 维度参数补丁断言）——
 * data[].embedding 按 index 归位、结构不符/非法 JSON fail-fast 抛 RemoteException；
 * 请求体在正配置维度时带 dimensions 参数（MRL 降维契约 1536）。
 */
class AbstractOpenAIStyleEmbeddingClientTest {

    @Test
    void parseShouldExtractVectorsInOrder() {
        String body = "{\"data\":["
                + "{\"index\":0,\"embedding\":[0.1,0.2,0.3]},"
                + "{\"index\":1,\"embedding\":[0.4,0.5,0.6]}],"
                + "\"usage\":{\"prompt_tokens\":10}}";
        List<float[]> vectors = AbstractOpenAIStyleEmbeddingClient.parseEmbeddings(body);
        assertEquals(2, vectors.size());
        assertArrayEquals(new float[] {0.1f, 0.2f, 0.3f}, vectors.get(0));
        assertArrayEquals(new float[] {0.4f, 0.5f, 0.6f}, vectors.get(1));
    }

    @Test
    void parseShouldRejectMissingDataArray() {
        RemoteException error = assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"object\":\"list\"}"));
        assertTrue(error.getMessage().contains("data"));
    }

    @Test
    void parseShouldRejectEmptyData() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"data\":[]}"));
    }

    @Test
    void parseShouldRejectMissingEmbeddingField() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("{\"data\":[{\"index\":0}]}"));
    }

    @Test
    void parseShouldRejectMalformedJson() {
        assertThrows(RemoteException.class,
                () -> AbstractOpenAIStyleEmbeddingClient.parseEmbeddings("not-a-json"));
    }

    @Test
    void embedShouldSendDimensionsWhenConfiguredPositive() {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        StubEmbeddingClient client = new StubEmbeddingClient(1536, capturedBody);
        List<float[]> vectors = client.embed(List.of("hello", "world"));

        assertEquals(1, vectors.size());
        JsonObject payload = JsonParser.parseString(capturedBody.get()).getAsJsonObject();
        assertEquals("stub-model", payload.get("model").getAsString());
        assertTrue(payload.has("dimensions"), "请求体必须包含 dimensions 参数");
        assertEquals(1536, payload.get("dimensions").getAsInt());
        assertEquals(2, payload.getAsJsonArray("input").size());
    }

    @Test
    void embedShouldNotSendDimensionsWhenConfiguredZero() {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        StubEmbeddingClient client = new StubEmbeddingClient(0, capturedBody);
        client.embed(List.of("hello"));

        JsonObject payload = JsonParser.parseString(capturedBody.get()).getAsJsonObject();
        assertFalse(payload.has("dimensions"), "非法维度（<=0）不应携带 dimensions 参数");
    }

    /**
     * 打桩嵌入客户端：OkHttp Interceptor 捕获请求体并返回最小合法响应（不新增依赖）。
     */
    private static final class StubEmbeddingClient extends AbstractOpenAIStyleEmbeddingClient {

        private StubEmbeddingClient(int dimension, AtomicReference<String> capturedBody) {
            super("http://stub.local", "", "/v1/embeddings", "stub-model", dimension,
                    stubHttpClient(capturedBody));
        }

        @Override
        public String provider() {
            return "stub";
        }

        private static OkHttpClient stubHttpClient(AtomicReference<String> capturedBody) {
            return new OkHttpClient.Builder().addInterceptor(chain -> {
                Buffer buffer = new Buffer();
                chain.request().body().writeTo(buffer);
                capturedBody.set(buffer.readUtf8());
                return new Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(ResponseBody.create(
                                "{\"data\":[{\"index\":0,\"embedding\":[0.1,0.2]}]}",
                                MediaType.parse("application/json; charset=utf-8")))
                        .build();
            }).build();
        }
    }
}
