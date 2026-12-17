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
 * TicketMcpExecutor 确定性单测：不依赖网络与外部数据源，
 * 全部断言锚定硬编码固定值（见 executor 类注释的数据语义说明）。
 */
class TicketMcpExecutorTest {

    private final TicketMcpExecutor executor = new TicketMcpExecutor();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void toolIdShouldMatchContract() {
        McpServerFeatures.SyncToolSpecification spec = executor.get();
        assertThat(spec.tool().name()).isEqualTo("ticket_query");
        assertThat(spec.tool().description()).isNotBlank();
    }

    @Test
    void inputSchemaShouldRequireTicketIdParameter() {
        McpSchema.JsonSchema schema = executor.get().tool().inputSchema();
        assertThat(schema.type()).isEqualTo("object");
        assertThat(schema.required()).containsExactly("ticket_id");
        assertThat(schema.properties()).containsKey("ticket_id");
    }

    @Test
    void callShouldReturnDeterministicJsonWithEchoedTicketId() throws Exception {
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("ticket_query", Map.of("ticket_id", "T-2026-0001")));

        assertThat(result.isError()).isFalse();
        assertThat(result.content()).hasSize(1);
        assertThat(result.content().get(0)).isInstanceOf(McpSchema.TextContent.class);

        JsonNode payload = objectMapper.readTree(((McpSchema.TextContent) result.content().get(0)).text());
        assertThat(payload.get("ticket_id").asText()).isEqualTo("T-2026-0001");
        assertThat(payload.get("subject").asText()).isEqualTo("示例工单标题");
        assertThat(payload.get("status").asText()).isEqualTo("processing");
        assertThat(payload.get("priority").asText()).isEqualTo("P2");
        assertThat(payload.get("assignee").asText()).isEqualTo("客服A组");
        assertThat(payload.get("created_at").asText()).isEqualTo("2026-12-17 09:00:00");
    }

    @Test
    void repeatedCallsShouldProduceIdenticalOutput() {
        McpSchema.CallToolRequest request = new McpSchema.CallToolRequest("ticket_query",
                Map.of("ticket_id", "T-2026-0042"));
        String first = textOf(executor.get().callHandler().apply(null, request));
        String second = textOf(executor.get().callHandler().apply(null, request));
        assertThat(first).isEqualTo(second);
    }

    @Test
    void missingTicketIdShouldFallBackWithoutError() throws Exception {
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("ticket_query", Map.of()));

        assertThat(result.isError()).isFalse();
        JsonNode payload = objectMapper.readTree(textOf(result));
        assertThat(payload.get("ticket_id").asText()).isEqualTo("未知工单");
    }

    private String textOf(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
}
