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

import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * YouComSearchMcpExecutor 确定性单测：真实 HTTP 访问以子类覆写 {@code fetchResults}
 * 注入固定响应体（替身隔离点，见 executor 类注释的可测性说明），零网络依赖。
 */
class YouComSearchMcpExecutorTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void toolIdShouldMatchContract() {
        YouComSearchMcpExecutor executor = newExecutor("test-key", null);
        McpServerFeatures.SyncToolSpecification spec = executor.get();
        assertThat(spec.tool().name()).isEqualTo("youcom_search");
        assertThat(spec.tool().description()).isNotBlank();
    }

    @Test
    void inputSchemaShouldRequireQueryParameter() {
        McpSchema.JsonSchema schema = newExecutor("test-key", null).get().tool().inputSchema();
        assertThat(schema.type()).isEqualTo("object");
        assertThat(schema.required()).containsExactly("query");
        assertThat(schema.properties()).containsKey("query");
        assertThat(schema.properties()).containsKey("num_web_results");
    }

    @Test
    void missingApiKeyShouldReturnErrorResultWithoutNetworkCall() {
        YouComSearchMcpExecutor executor = newExecutor("", null);
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("youcom_search", Map.of("query", "any")));

        assertThat(result.isError()).isTrue();
        assertThat(textOf(result)).contains("YDC_API_KEY 未配置");
    }

    @Test
    void blankQueryShouldReturnErrorResult() {
        YouComSearchMcpExecutor executor = newExecutor("test-key", null);
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("youcom_search", Map.of("query", " ")));

        assertThat(result.isError()).isTrue();
        assertThat(textOf(result)).contains("query 参数不能为空");
    }

    @Test
    void fetchFailureShouldConvergeToErrorResult() {
        YouComSearchMcpExecutor executor = newExecutor("test-key",
                (query, numWebResults) -> { throw new IllegalStateException("模拟网络中断"); });
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("youcom_search", Map.of("query", "知识库")));

        assertThat(result.isError()).isTrue();
        assertThat(textOf(result)).contains("联网搜索失败").contains("模拟网络中断");
    }

    @Test
    void successShouldParseHitsIntoLlmFriendlyJson() throws Exception {
        String fixedResponse = """
                {"hits":[
                    {"url":"https://example.com/a","title":"示例标题A","description":"示例描述A",
                     "snippets":["片段A1","片段A2"]},
                    {"url":"https://example.com/b","title":"示例标题B","description":"示例描述B","snippets":[]}
                ],"latency":123}
                """;
        YouComSearchMcpExecutor executor = newExecutor("test-key", (query, numWebResults) -> fixedResponse);
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("youcom_search", Map.of("query", "知行")));

        assertThat(result.isError()).isFalse();
        JsonNode payload = objectMapper.readTree(textOf(result));
        assertThat(payload.get("query").asText()).isEqualTo("知行");
        assertThat(payload.get("result_count").asInt()).isEqualTo(2);
        assertThat(payload.get("results").get(0).get("url").asText()).isEqualTo("https://example.com/a");
        assertThat(payload.get("results").get(0).get("snippets").get(1).asText()).isEqualTo("片段A2");
        assertThat(payload.get("results").get(1).get("snippets").isEmpty()).isTrue();
    }

    @Test
    void repeatedSuccessCallsShouldProduceIdenticalOutput() {
        String fixedResponse = """
                {"hits":[{"url":"https://example.com/x","title":"标题X","description":"描述X","snippets":["片段X"]}],\"latency\":10}
                """;
        YouComSearchMcpExecutor executor = newExecutor("test-key", (query, numWebResults) -> fixedResponse);
        McpSchema.CallToolRequest request = new McpSchema.CallToolRequest("youcom_search", Map.of("query", "确定性"));
        String first = textOf(executor.get().callHandler().apply(null, request));
        String second = textOf(executor.get().callHandler().apply(null, request));
        assertThat(first).isEqualTo(second);
    }

    /**
     * 构造被测 executor：apiKey 指定；fetch 替身以双参数函数注入（null = 不覆写，仅用于不触网的用例）。
     */
    private YouComSearchMcpExecutor newExecutor(String apiKey, FetchStub fetchStub) {
        return new YouComSearchMcpExecutor(apiKey) {
            @Override
            protected String fetchResults(String query, Integer numWebResults) {
                if (fetchStub != null) {
                    return fetchStub.apply(query, numWebResults);
                }
                return super.fetchResults(query, numWebResults);
            }
        };
    }

    /** fetch 替身函数签名（与被覆写方法对齐）。 */
    private interface FetchStub {

        String apply(String query, Integer numWebResults);
    }

    private String textOf(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
}
