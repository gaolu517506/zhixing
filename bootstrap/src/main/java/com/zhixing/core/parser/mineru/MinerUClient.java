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

package com.zhixing.core.parser.mineru;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

/**
 * MinerU SaaS HTTP 客户端：批量提交（取上传票据）/ 上传文件 / 查询批次状态 /
 * 下载解析结果；JSON 解析容错（字段缺失按 UNKNOWN 处理不抛）。
 */
@Component
public class MinerUClient {

    private final MinerUProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public MinerUClient(MinerUProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * 提交批量解析任务，返回批次 ID 与上传票据。
     */
    public BatchUploadTicket submitBatch(List<String> fileNames) {
        try {
            String payload = objectMapper.writeValueAsString(BatchSubmitRequest.builder()
                    .enableTable(properties.getEnableTable())
                    .enableFormula(properties.getEnableFormula())
                    .language(properties.getLanguage())
                    .fileNameList(fileNames)
                    .build());
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getApiUrl() + "/file-urls/batch"))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode data = root.path("data");
            List<String> urls = objectMapper.convertValue(data.path("fileUrls"),
                    objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
            return BatchUploadTicket.builder()
                    .batchId(data.path("batchId").asText())
                    .uploadUrls(urls)
                    .build();
        } catch (Exception ex) {
            throw new IllegalStateException("MinerU 批量提交失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 上传单文件到预签名 URL（PUT，无鉴权头）。
     */
    public void uploadFile(String uploadUrl, byte[] content) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uploadUrl))
                    .header("Content-Type", "application/octet-stream")
                    .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                    .build();
            httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (Exception ex) {
            throw new IllegalStateException("MinerU 文件上传失败: " + ex.getMessage(), ex);
        }
    }

    /**
     * 查询批次状态并抽取首个文件的任务状态快照。
     */
    public MinerUTaskState queryBatch(String batchId, String fileName) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(properties.getApiUrl() + "/extract-results/batch/" + batchId))
                    .header("Authorization", "Bearer " + properties.getApiKey())
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode result = root.path("data").path("extractResult").path(0);
            return MinerUTaskState.builder()
                    .batchId(batchId)
                    .fileName(fileName)
                    .status(MinerUStatus.of(result.path("state").asText()))
                    .resultUrl(result.path("fullZipUrl").asText(null))
                    .errorMessage(result.path("errMessage").asText(null))
                    .build();
        } catch (Exception ex) {
            return MinerUTaskState.builder().batchId(batchId).fileName(fileName)
                    .status(MinerUStatus.UNKNOWN).errorMessage(ex.getMessage()).build();
        }
    }

    /**
     * 下载解析结果字节。
     */
    public byte[] downloadResult(String resultUrl) {
        try {
            HttpRequest request = HttpRequest.newBuilder().uri(URI.create(resultUrl)).GET().build();
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            return response.body();
        } catch (Exception ex) {
            throw new IllegalStateException("MinerU 结果下载失败: " + ex.getMessage(), ex);
        }
    }
}
