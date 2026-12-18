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

package com.zhixing.ingestion.util;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * HTTP 抓取辅助：JDK HttpClient 的 GET/POST 封装，支持条件请求头（If-None-Match/If-Modified-Since）
 * 与 304 短路语义，返回响应体与关键响应头。
 */
@Component
public class HttpClientHelper {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    /**
     * 发起 GET（可带条件头）；返回响应封装。
     */
    public HttpFetchResponse get(String url, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .GET();
            if (headers != null) {
                headers.forEach(builder::header);
            }
            HttpResponse<byte[]> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            return new HttpFetchResponse(
                    response.statusCode(),
                    response.body(),
                    response.headers().firstValue("ETag").orElse(null),
                    response.headers().firstValue("Last-Modified").orElse(null),
                    response.headers().firstValue("Content-Type").orElse(null));
        } catch (Exception ex) {
            throw new IllegalStateException("HTTP GET 失败: " + url + " - " + ex.getMessage(), ex);
        }
    }

    /**
     * 发起 POST（JSON 体）；返回响应字符串。
     */
    public String postJson(String url, String jsonBody, Map<String, String> headers) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder().uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonBody == null ? "{}" : jsonBody));
            if (headers != null) {
                headers.forEach(builder::header);
            }
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("HTTP POST 状态异常: " + response.statusCode() + " - " + url);
            }
            return response.body();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("HTTP POST 失败: " + url + " - " + ex.getMessage(), ex);
        }
    }

    /**
     * 抓取响应封装。
     */
    public record HttpFetchResponse(int statusCode, byte[] body, String etag, String lastModified,
                                    String contentType) {

        /** 是否 304 未修改（条件请求短路） */
        public boolean notModified() {
            return statusCode == 304;
        }

        /** 是否 2xx 成功 */
        public boolean ok() {
            return statusCode >= 200 && statusCode < 300;
        }
    }
}
