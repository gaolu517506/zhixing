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
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * YouComSearchMcpExecutor 真联网 LiveTest：YDC_API_KEY 门控——
 * 环境变量未配置时经 {@code Assumptions.assumeTrue} 自动跳过（skipped 非失败），
 * 不阻塞无 key 环境的 `./mvnw test` 全绿；配置后随全量测试真调 You.com Search API。
 */
class YouComSearchMcpExecutorLiveTest {

    private static final String API_KEY = System.getenv("YDC_API_KEY");

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void liveSearchShouldReturnHitsFromRealEndpoint() throws Exception {
        Assumptions.assumeTrue(API_KEY != null && !API_KEY.isBlank(),
                "YDC_API_KEY 未配置，LiveTest 门控跳过（确定性链路已由 YouComSearchMcpExecutorTest 覆盖）");

        YouComSearchMcpExecutor executor = new YouComSearchMcpExecutor(API_KEY);
        McpSchema.CallToolResult result = executor.get()
                .callHandler()
                .apply(null, new McpSchema.CallToolRequest("youcom_search", Map.of("query", "Agentic RAG", "num_web_results", 3)));

        assertThat(result.isError()).as("真联网调用应成功；失败文案：%s", textOf(result)).isFalse();
        JsonNode payload = objectMapper.readTree(textOf(result));
        assertThat(payload.get("query").asText()).isEqualTo("Agentic RAG");
        assertThat(payload.get("result_count").asInt()).isGreaterThanOrEqualTo(1);
        assertThat(payload.get("results").get(0).get("url").asText()).startsWith("http");
    }

    private String textOf(McpSchema.CallToolResult result) {
        return ((McpSchema.TextContent) result.content().get(0)).text();
    }
}
