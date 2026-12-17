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

package com.zhixing.mcp.config;

import java.util.List;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP 服务装配：Streamable HTTP 传输 + 同步 MCP 服务器。
 *
 * <p>三项装配职责（结构契约 §3.4 / 配置契约 §10）：
 * <ul>
 * <li>{@link HttpServletStreamableServerTransportProvider}：Streamable HTTP 传输提供者，
 * 显式注入 Jackson 2 JSON 映射器（与本服务 classpath 上的 mcp-json-jackson2 匹配）；</li>
 * <li>{@link ServletRegistrationBean}：将该 HttpServlet 注册到路径 {@code /mcp}；</li>
 * <li>{@link McpSyncServer}：serverInfo 契约冻结为 {@code ("zhixing-mcp-server", "0.0.1")}，
 * 汇集容器内全部 {@link McpServerFeatures.SyncToolSpecification}——各 executor 以
 * {@code Supplier<SyncToolSpecification>} bean 形式贡献工具规范，新增工具无需改动本类。</li>
 * </ul>
 */
@Configuration
public class McpServerConfig {

    /** MCP 端点路径（配置契约 §10：Streamable HTTP Servlet 注册于 /mcp）。 */
    public static final String MCP_ENDPOINT = "/mcp";

    /** 服务名（契约冻结）。 */
    public static final String SERVER_NAME = "zhixing-mcp-server";

    /** 服务版本（契约冻结）。 */
    public static final String SERVER_VERSION = "0.0.1";

    @Bean
    public HttpServletStreamableServerTransportProvider mcpTransportProvider() {
        return HttpServletStreamableServerTransportProvider.builder()
                .jsonMapper(new JacksonMcpJsonMapper(new ObjectMapper()))
                .mcpEndpoint(MCP_ENDPOINT)
                .build();
    }

    @Bean
    public ServletRegistrationBean<HttpServletStreamableServerTransportProvider> mcpServletRegistration(
            HttpServletStreamableServerTransportProvider mcpTransportProvider) {
        return new ServletRegistrationBean<>(mcpTransportProvider, MCP_ENDPOINT);
    }

    @Bean
    public McpSyncServer mcpSyncServer(HttpServletStreamableServerTransportProvider mcpTransportProvider,
            List<Supplier<McpServerFeatures.SyncToolSpecification>> toolContributors) {
        McpServerFeatures.SyncToolSpecification[] specifications = toolContributors.stream()
                .map(Supplier::get)
                .toArray(McpServerFeatures.SyncToolSpecification[]::new);
        return McpServer.sync(mcpTransportProvider)
                .serverInfo(SERVER_NAME, SERVER_VERSION)
                .tools(specifications)
                .build();
    }
}
