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
 * WeatherMcpExecutor 确定性单测：不依赖网络与外部数据源，
 * 全部断言锚定硬编码固定值（见 executor 类注释的数据语义说明）。
 */
class WeatherMcpExecutorTest {

    private final WeatherMcpExecutor executor = new WeatherMcpExecutor();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void toolIdShouldMatchContract() {
        McpServerFeatures.SyncToolSpecification spec = executor.get();
        assertThat(spec.tool().name()).isEqualTo("weather_query");
        assertThat(spec.tool().description()).isNotBlank();
    }

    @Test
    void inputSchemaShouldRequireCityParameter() {
        McpSchema.JsonSchema schema = executor.get().tool().inputSchema();
        assertThat(schema.type()).isEqualTo("object");
        assertThat(schema.required()).containsExactly("city");
        assertThat(schema.properties()).containsKey("city");
    }

    @Test
    void callShouldReturnDeterministicJsonWithEchoedCity() throws Exception {
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("weather_query", Map.of("city", "杭州")));

        assertThat(result.isError()).isFalse();
        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0)).isInstanceOf(McpSchema.TextContent.class);

        JsonNode payload = objectMapper.readTree(((McpSchema.TextContent) result.content().get(0)).text());
        assertThat(payload.get("city").asText()).isEqualTo("杭州");
        assertThat(payload.get("weather").asText()).isEqualTo("晴");
        assertThat(payload.get("temperature").asText()).isEqualTo("22℃");
        assertThat(payload.get("wind").asText()).isEqualTo("东南风2级");
        assertThat(payload.get("humidity").asText()).isEqualTo("45%");
        assertThat(payload.get("report_time").asText()).isEqualTo("2026-12-17 08:00:00");
    }

    @Test
    void repeatedCallsShouldProduceIdenticalOutput() {
        McpSchema.CallToolRequest request = new McpSchema.CallToolRequest("weather_query", Map.of("city", "北京"));
        String first = textOf(executor.get().callHandler().apply(null, request));
        String second = textOf(executor.get().callHandler().apply(null, request));
        assertThat(first).isEqualTo(second);
    }

    @Test
    void missingCityShouldFallBackWithoutError() throws Exception {
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("weather_query", Map.of()));

        assertThat(result.isError()).isFalse();
        JsonNode payload = objectMapper.readTree(textOf(result));
        assertThat(payload.get("city").asText()).isEqualTo("未知城市");
    }

    private String textOf(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
}
