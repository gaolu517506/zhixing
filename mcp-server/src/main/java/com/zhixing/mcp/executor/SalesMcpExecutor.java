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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.stereotype.Component;

/**
 * 销售数据查询 MCP 工具（工具 ID 契约冻结：sales_query）。
 *
 * <p><b>数据语义</b>：本工具为确定性示例实现。真实服务中销售查询会对接业务数据库，
 * 重建版按票据要求不接入任何外部数据源——返回固定示例 JSON（数据非真实销售数据，
 * 仅用于演示 MCP 工具链路的参数抽取 → 工具执行 → 结果回传全程）。响应中
 * {@code date} 字段回显调用入参，其余字段为硬编码固定值，输出完全可复现，
 * 单元测试与端到端验收均以此为确定性锚点。
 *
 * <p>以 {@code Supplier<SyncToolSpecification>} 形式向容器贡献工具规范，
 * 由 {@code McpServerConfig} 汇集注册。
 */
@Component
public class SalesMcpExecutor implements Supplier<McpServerFeatures.SyncToolSpecification> {

    /** 工具 ID（契约冻结：sales_query）。 */
    public static final String TOOL_ID = "sales_query";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public McpServerFeatures.SyncToolSpecification get() {
        McpSchema.Tool tool = McpSchema.Tool.builder()
                .name(TOOL_ID)
                .description("销售数据查询（确定性示例数据，非真实销售数据）：入参 date，返回固定示例 JSON")
                .inputSchema(new McpSchema.JsonSchema("object",
                        Map.of("date", Map.of("type", "string", "description", "查询日期，格式 yyyy-MM-dd，如：2026-12-17")),
                        List.of("date"), null, null, null))
                .build();
        return McpServerFeatures.SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    Object date = request.arguments().getOrDefault("date", "未知日期");
                    return McpSchema.CallToolResult.builder()
                            .addTextContent(sampleJson(String.valueOf(date)))
                            .isError(false)
                            .build();
                })
                .build();
    }

    /**
     * 构造确定性示例 JSON：date 回显入参，其余字段硬编码固定值。
     */
    private String sampleJson(String date) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("date", date);
        payload.put("gross_sales", "125860.00");
        payload.put("order_count", 328);
        payload.put("top_category", "办公用品");
        payload.put("currency", "CNY");
        try {
            return OBJECT_MAPPER.writeValueAsString(payload);
        }
        catch (JsonProcessingException ex) {
            throw new IllegalStateException("销售示例 JSON 序列化失败", ex);
        }
    }
}
