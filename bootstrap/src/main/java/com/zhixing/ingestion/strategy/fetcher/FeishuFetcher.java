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

package com.zhixing.ingestion.strategy.fetcher;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.zhixing.ingestion.domain.context.DocumentSource;
import com.zhixing.ingestion.domain.enums.SourceType;
import com.zhixing.ingestion.util.HttpClientHelper;
import com.zhixing.ingestion.util.JsonResponseParser;

import cn.hutool.crypto.digest.DigestUtil;
import cn.hutool.json.JSONObject;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * 飞书文档抓取器：tenant_access_token 获取 + docx raw_content 拉取；
 * credentials 需提供 appId/appSecret（或直接 tenantToken），location 为文档 ID 或文档 URL。
 * 真连验证经环境变量门控（FEISHU_APP_ID 在场才跑真实 API 调用测试）。
 */
@Component
@RequiredArgsConstructor
public class FeishuFetcher implements DocumentFetcher {

    private static final String DEFAULT_BASE = "https://open.feishu.cn";

    private final HttpClientHelper httpClientHelper;
    private final JsonResponseParser jsonResponseParser;

    @Override
    public boolean supports(SourceType sourceType) {
        return sourceType == SourceType.FEISHU;
    }

    @Override
    public FetchResult fetch(DocumentSource source) {
        String base = "https://open.feishu.cn";
        String token = resolveTenantToken(source);
        String docId = extractDocumentId(source.getLocation());
        String rawContent = fetchRawContent(base, docId, token);
        byte[] body = rawContent.getBytes(StandardCharsets.UTF_8);
        String fileName = source.getFileName() != null && !source.getFileName().isBlank()
                ? source.getFileName() : docId + ".txt";
        return FetchResult.builder()
                .notModified(false)
                .content(body)
                .contentHash(DigestUtil.sha256Hex(body))
                .etag(DigestUtil.sha256Hex(body))
                .fileName(fileName)
                .fileType("txt")
                .build();
    }

    /**
     * 解析 tenant 访问令牌：credentials.tenantToken 优先，否则 appId/appSecret 换取。
     */
    public String resolveTenantToken(DocumentSource source) {
        Map<String, String> credentials = source.getCredentials();
        if (credentials == null) {
            throw new IllegalStateException("飞书来源缺少 credentials（appId/appSecret）");
        }
        String tenantToken = credentials.get("tenantToken");
        if (tenantToken != null && !tenantToken.isBlank()) {
            return tenantToken;
        }
        String appId = credentials.get("appId");
        String appSecret = credentials.get("appSecret");
        if (appId == null || appSecret == null) {
            throw new IllegalStateException("飞书来源凭证不完整：需 tenantToken 或 appId + appSecret");
        }
        String payload = "{\"app_id\":\"" + appId + "\",\"app_secret\":\"" + appSecret + "\"}";
        String response = httpClientHelper.postJson(DEFAULT_BASE + "/open-apis/auth/v3/tenant_access_token/internal",
                payload, null);
        JSONObject json = jsonResponseParser.parse(response);
        String code = jsonResponseParser.getString(json, "code", "0");
        if (!"0".equals(code)) {
            throw new IllegalStateException("飞书 tenant token 获取失败: " + jsonResponseParser.getString(json, "msg"));
        }
        String token = jsonResponseParser.getString(json, "tenant_access_token");
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("飞书 tenant token 响应缺少 tenant_access_token");
        }
        return token;
    }

    /**
     * 拉取 docx 纯文本正文。
     */
    public String fetchRawContent(String base, String documentId, String tenantToken) {
        String url = base + "/open-apis/docx/v1/documents/" + documentId + "/raw_content";
        HttpClientHelper.HttpFetchResponse response = httpClientHelper.get(url,
                Map.of("Authorization", "Bearer " + tenantToken));
        String body = response.body() == null ? "" : new String(response.body(), StandardCharsets.UTF_8);
        JSONObject json = jsonResponseParser.parse(body);
        String code = jsonResponseParser.getString(json, "code", "0");
        if (!"0".equals(code)) {
            throw new IllegalStateException("飞书文档拉取失败: " + jsonResponseParser.getString(json, "msg"));
        }
        String content = jsonResponseParser.getString(json, "data.content");
        return content == null ? "" : content;
    }

    /**
     * 从文档 URL 或裸 ID 中提取 documentId（…/docx/{id}）。
     */
    public String extractDocumentId(String location) {
        if (location == null || location.isBlank()) {
            throw new IllegalStateException("飞书来源缺少 location（文档 ID 或 URL）");
        }
        int marker = location.indexOf("/docx/");
        if (marker >= 0) {
            String rest = location.substring(marker + "/docx/".length());
            int end = rest.indexOf('?');
            return end >= 0 ? rest.substring(0, end) : rest;
        }
        return location;
    }
}
