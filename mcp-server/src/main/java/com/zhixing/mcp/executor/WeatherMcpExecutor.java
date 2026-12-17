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
 * 天气查询 MCP 工具（工具 ID 契约冻结：weather_query）。
 *
 * <p><b>数据语义</b>：本工具为确定性示例实现。真实服务中天气查询会调用外部天气 API，
 * 重建版按票据要求不接入任何外部数据源——返回固定示例 JSON（数据非真实气象数据，
 * 仅用于演示 MCP 工具链路的参数抽取 → 工具执行 → 结果回传全程）。响应中 {@code city}
 * 字段回显调用入参，其余字段为硬编码固定值，输出完全可复现，单元测试与端到端验收
 * 均以此为确定性锚点。
 *
 * <p>以 {@code Supplier<SyncToolSpecification>} 形式向容器贡献工具规范，
 * 由 {@code McpServerConfig} 汇集注册。
 */
@Component
public class WeatherMcpExecutor implements Supplier<McpServerFeatures.SyncToolSpecification> {

    /** 工具 ID（契约冻结：weather_query）。 */
    public static final String TOOL_ID = "weather_query";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Override
    public McpServerFeatures.SyncToolSpecification get() {
        McpSchema.Tool tool = McpSchema.Tool.builder()
                .name(TOOL_ID)
                .description("城市天气查询（确定性示例数据，非真实气象数据）：入参 city，返回固定示例 JSON")
                .inputSchema(new McpSchema.JsonSchema("object",
                        Map.of("city", Map.of("type", "string", "description", "城市名称，如：北京")),
                        List.of("city"), null, null, null))
                .build();
        return McpServerFeatures.SyncToolSpecification.builder()
                .tool(tool)
                .callHandler((exchange, request) -> {
                    Object city = request.arguments().getOrDefault("city", "未知城市");
                    return McpSchema.CallToolResult.builder()
                            .addTextContent(sampleJson(String.valueOf(city)))
                            .isError(false)
                            .build();
                })
                .build();
    }

    /**
     * 构造确定性示例 JSON：city 回显入参，其余字段硬编码固定值。
     */
    private String sampleJson(String city) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("city", city);
        payload.put("weather", "晴");
        payload.put("temperature", "22℃");
        payload.put("wind", "东南风2级");
        payload.put("humidity", "45%");
        payload.put("report_time", "2026-12-17 08:00:00");
        try {
            return OBJECT_MAPPER.writeValueAsString(payload);
        }
        catch (JsonProcessingException ex) {
            throw new IllegalStateException("天气示例 JSON 序列化失败", ex);
        }
    }
}
