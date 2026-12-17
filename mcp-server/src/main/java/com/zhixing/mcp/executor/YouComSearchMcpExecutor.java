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

package com.zhixing.mcp.executor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * 联网搜索 MCP 工具（工具 ID 契约冻结：youcom_search）——四工具中唯一的真实外部调用。
 *
 * <p><b>外部端点实证登记（2026-12-17）</b>：You.com Search API——
 * {@code GET https://api.ydc-index.io/search}，认证请求头 {@code X-API-Key}；
 * 请求参数 {@code query}（必填）、{@code num_web_results}（1–20）、{@code freshness}
 * （day/week/month/year）、{@code offset}（0–9）、{@code country}（两字母代码）、
 * {@code safesearch}（off/moderate/strict）；响应顶层 {@code hits}（数组，元素含
 * url/title/description/favicon_url/thumbnail_url/snippets）+ {@code latency}。
 * 实证链：官方文档站 documentation.ydc.com 本窗口网络不可达（TLS 连接被重置，
 * 三通道复测）；上述端点/认证/参数/响应形状经 <b>AWS Marketplace 官方列表页</b>
 * （You.com 发布渠道）与<b>端点无 key 直接探测</b>（GET 返回 HTTP 403 Forbidden，
 * AWS API Gateway）双源交叉实证。错误码：401 密钥无效 / 429 超速率限制 / 500 服务端错误。
 *
 * <p><b>凭据门控</b>：API key 取自进程环境变量 {@code YDC_API_KEY}（config.md §8，
 * Spring 占位符默认空）。未配置时不发起网络调用，工具返回 {@code isError=true}
 * 的明确提示；网络异常同样收敛为 isError=true 的错误文案，不向 MCP 客户端抛裸异常。
 *
 * <p><b>可测性</b>：真实 HTTP 访问隔离在 {@link #fetchResults} 单一方法，
 * 确定性单测以子类覆写注入固定响应体；真联网验证由 LiveTest 承担（key 门控）。
 *
 * <p>以 {@code Supplier<SyncToolSpecification>} 形式向容器贡献工具规范，
 * 由 {@code McpServerConfig} 汇集注册。
 */
@Component
public class YouComSearchMcpExecutor implements Supplier<McpServerFeatures.SyncToolSpecification> {

    /** 工具 ID（契约冻结：youcom_search）。 */
    public static final String TOOL_ID = "youcom_search";

    /** Search API 端点（实证登记见类注释）。 */
    public static final String SEARCH_ENDPOINT = "https://api.ydc-index.io/search";

    /** num_web_results 合法区间上界（官方文档：1–20）。 */
    private static final int MAX_WEB_RESULTS = 20;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final String apiKey;

    private final RestClient restClient;

    public YouComSearchMcpExecutor(@Value("${YDC_API_KEY:}") String apiKey) {
        this.apiKey = apiKey;
        this.restClient = RestClient.create();
    }

    @Override
    public McpServerFeatures.SyncToolSpecification get() {
        McpSchema.Tool tool = McpSchema.Tool.builder()
                .name(TOOL_ID)
                .description("联网搜索（You.com Search API，需 YDC_API_KEY）：入参 query，返回网页结果列表 JSON")
                .inputSchema(new McpSchema.JsonSchema("object",
                        Map.of("query", Map.of("type", "string", "description", "搜索关键词"),
                                "num_web_results", Map.of("type", "integer", "description", "最大返回条数，1–20，可选")),
                        List.of("query"), null, null, null))
                .build();
        return McpServerFeatures.SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> handleCall(request))
                .build();
    }

    private McpSchema.CallToolResult handleCall(McpSchema.CallToolRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            return errorResult("YDC_API_KEY 未配置：youcom_search 为真实联网工具，需在进程环境变量配置 YDC_API_KEY 后可用");
        }
        String query = String.valueOf(request.arguments().getOrDefault("query", "")).trim();
        if (query.isEmpty()) {
            return errorResult("query 参数不能为空");
        }
        try {
            String body = fetchResults(query, parseNumWebResults(request.arguments().get("num_web_results")));
            return successResult(query, body);
        }
        catch (Exception ex) {
            return errorResult("联网搜索失败：" + ex.getClass().getSimpleName() + " - " + ex.getMessage());
        }
    }

    /**
     * 真实 HTTP 访问唯一隔离点：GET 端点 + X-API-Key；测试以子类覆写本方法注入固定响应。
     */
    protected String fetchResults(String query, Integer numWebResults) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(SEARCH_ENDPOINT)
                .queryParam("query", query);
        if (numWebResults != null) {
            builder.queryParam("num_web_results", Math.min(Math.max(numWebResults, 1), MAX_WEB_RESULTS));
        }
        return restClient.get()
                .uri(builder.build().encode().toUri())
                .header("X-API-Key", apiKey)
                .retrieve()
                .body(String.class);
    }

    /**
     * 解析端点原始响应：hits 数组压缩为 LLM 友好的 results JSON（query 回显 + 条目数 + 精简字段）。
     */
    private McpSchema.CallToolResult successResult(String query, String rawBody) throws Exception {
        JsonNode hits = OBJECT_MAPPER.readTree(rawBody).path("hits");
        List<Map<String, Object>> results = new ArrayList<>();
        for (JsonNode hit : hits) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("url", hit.path("url").asText());
            item.put("title", hit.path("title").asText());
            item.put("description", hit.path("description").asText());
            List<String> snippets = new ArrayList<>();
            hit.path("snippets").forEach(snippet -> snippets.add(snippet.asText()));
            item.put("snippets", snippets);
            results.add(item);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("query", query);
        payload.put("result_count", results.size());
        payload.put("results", results);
        return McpSchema.CallToolResult.builder()
                .addTextContent(OBJECT_MAPPER.writeValueAsString(payload))
                .isError(false)
                .build();
    }

    /**
     * num_web_results 入参宽容解析：数字取整并夹紧到 1–20；非法或缺省返回 null（交由端点默认值）。
     */
    private Integer parseNumWebResults(Object raw) {
        if (raw instanceof Number number) {
            return number.intValue();
        }
        return null;
    }

    private McpSchema.CallToolResult errorResult(String message) {
        return McpSchema.CallToolResult.builder()
                .addTextContent(message)
                .isError(true)
                .build();
    }
}
