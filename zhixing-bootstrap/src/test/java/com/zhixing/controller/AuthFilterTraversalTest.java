package com.zhixing.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AuthFilter 白名单精确化与防穿越（F-08，T9-1 任务书 37 §3.7）：无凭据下三种形态
 * ——前缀搭车（/api/auth/setupxyz）、点段穿越（/../）、编码点段（/%2e%2e/）——
 * 均不得绕过认证过滤器。断言落到认证判定（401 + A0005）而非白名单放行
 * （放行态是无 handler 的 200 + A0004，审计探针 P6/P8 实证的绕过形态）。
 */
@SpringBootTest
@AutoConfigureMockMvc
class AuthFilterTraversalTest {

    @Autowired
    private MockMvc mockMvc;

    private void expectAuthGate(String path) throws Exception {
        mockMvc.perform(get(path)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("A0005"));
    }

    @Test
    void 前缀搭车_setupxyz_不进白名单() throws Exception {
        expectAuthGate("/api/auth/setupxyz");
    }

    @Test
    void 点段穿越_setup两段点_不进白名单() throws Exception {
        expectAuthGate("/api/auth/setup/../me");
    }

    @Test
    void 编码点段穿越_setup编码点段_dev_echo_不进白名单() throws Exception {
        expectAuthGate("/api/auth/setup/%2e%2e/dev/echo");
    }

    @Test
    void 编码大小写混合与尾段变体_一律严格侧() throws Exception {
        expectAuthGate("/api/auth/setup/%2E%2E/me");
        expectAuthGate("/api/auth/setup-status/../me");
        expectAuthGate("/api/auth/setup/..%2Fme");
    }

    @Test
    void 精确白名单_合法路径未认证仍可达() throws Exception {
        // 收敛后白名单本体不受影响：setup / setup-status 精确命中依旧放行
        mockMvc.perform(get("/api/auth/setup-status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        mockMvc.perform(get("/api/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }
}
