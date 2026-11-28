package com.zhixing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceNode;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.AuthSessionMapper;
import com.zhixing.dao.mapper.AuthUserMapper;
import com.zhixing.dao.mapper.QaSessionMapper;
import com.zhixing.dao.mapper.TraceNodeMapper;
import com.zhixing.dao.mapper.TraceRunMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TraceControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private TraceRunMapper runMapper;
    @Autowired
    private TraceNodeMapper nodeMapper;
    @Autowired
    private QaSessionMapper sessionMapper;
    @Autowired
    private AuthUserMapper authUserMapper;
    @Autowired
    private AuthSessionMapper authSessionMapper;

    private TestAuth.SeededUser admin;
    private TestAuth.SeededUser other;
    private long qaRunId;
    private long ingestRunId;
    private long ownedSessionId;
    private long otherSessionId;
    private final List<Long> seededRunIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        admin = TestAuth.seed(authUserMapper, authSessionMapper, "trace-admin-" + tag, "ADMIN");
        other = TestAuth.seed(authUserMapper, authSessionMapper, "trace-other-" + tag, "USER");
        ownedSessionId = seedSession(admin.id());
        otherSessionId = seedSession(other.id());
        qaRunId = seedRun("QA", ownedSessionId, "COMPLETED", null);
        node(qaRunId, "vector_search", 1, "x".repeat(2500));
        node(qaRunId, "llm_chat", 2, "ok");
        ingestRunId = seedRun("INGEST", 3211L, "FAILED", "embed 401");
    }

    @AfterEach
    void cleanup() {
        TestAuth.cleanup(authUserMapper, authSessionMapper, admin);
        TestAuth.cleanup(authUserMapper, authSessionMapper, other);
        for (Long runId : seededRunIds) {
            nodeMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TraceNode>()
                    .eq(TraceNode::getRunId, runId));
            runMapper.deleteById(runId);
        }
        sessionMapper.deleteById(ownedSessionId);
        sessionMapper.deleteById(otherSessionId);
        seededRunIds.clear();
    }

    private long seedSession(long userId) {
        QaSession session = new QaSession();
        session.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        session.setUserId(userId);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        return session.getId();
    }

    private long seedRun(String bizType, long bizId, String status, String error) {
        TraceRun run = new TraceRun();
        run.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        run.setBizType(bizType);
        run.setBizId(bizId);
        run.setStatus(status);
        run.setErrorMsg(error);
        run.setTotalCostMs(123L);
        run.setCreatedAt(LocalDateTime.now());
        runMapper.insert(run);
        seededRunIds.add(run.getId());
        return run.getId();
    }

    private void node(long runId, String name, int seq, String input) {
        TraceNode node = new TraceNode();
        node.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        node.setRunId(runId);
        node.setName(name);
        node.setSeq(seq);
        node.setCostMs(5L);
        node.setInput(input);
        node.setOutput("output-" + seq);
        node.setStatus("SUCCESS");
        node.setCreatedAt(LocalDateTime.now());
        nodeMapper.insert(node);
    }

    @Test
    void 用户列表_ADMIN也仅本人且id为字符串() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trace/runs")
                        .header("Authorization", TestAuth.bearer(admin))
                        .param("bizType", "QA").param("page", "1").param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("items");
        List<String> ids = new ArrayList<>();
        items.forEach(item -> {
            assertThat(item.path("bizType").asText()).isEqualTo("QA");
            ids.add(item.path("id").asText());
        });
        assertThat(ids).contains(String.valueOf(qaRunId));
    }

    @Test
    void 用户列表_INGEST即使ADMIN也不可见() throws Exception {
        mockMvc.perform(get("/api/trace/runs")
                        .header("Authorization", TestAuth.bearer(admin))
                        .param("bizType", "INGEST").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0))
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void 运维列表_ADMIN可见INGEST() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/admin/trace/runs")
                        .header("Authorization", TestAuth.bearer(admin))
                        .param("bizType", "INGEST").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andReturn();
        JsonNode page = objectMapper.readTree(result.getResponse().getContentAsString()).path("data");
        assertThat(page.path("items").get(0).path("bizType").asText()).isEqualTo("INGEST");
        assertThat(page.path("size").asInt()).isEqualTo(1);
    }

    @Test
    void 用户详情_nodes按seq排序且input截断200字符() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trace/runs/" + qaRunId)
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.run.id").value(String.valueOf(qaRunId)))
                .andExpect(jsonPath("$.data.run.bizId").value(String.valueOf(ownedSessionId)))
                .andReturn();
        JsonNode nodes = objectMapper.readTree(result.getResponse().getContentAsString()).path("data").path("nodes");
        assertThat(nodes.size()).isEqualTo(2);
        assertThat(nodes.get(0).path("seq").asInt()).isEqualTo(1);
        assertThat(nodes.get(1).path("seq").asInt()).isEqualTo(2);
        String preview = nodes.get(0).path("input").asText();
        assertThat(preview).startsWith("x".repeat(200)).endsWith("…(truncated)")
                .hasSize(200 + "…(truncated)".length());
        assertThat(nodes.get(1).path("input").asText()).isEqualTo("ok");
    }

    @Test
    void 运维详情_原始inputOutput均屏蔽() throws Exception {
        mockMvc.perform(get("/api/admin/trace/runs/" + qaRunId)
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nodes[0].input").doesNotExist())
                .andExpect(jsonPath("$.data.nodes[0].output").doesNotExist())
                .andExpect(jsonPath("$.data.nodes[0].name").value("vector_search"));
    }

    @Test
    void 他人与不存在详情_用户入口统一A0004() throws Exception {
        long otherRunId = seedRun("QA", otherSessionId, "COMPLETED", null);
        mockMvc.perform(get("/api/trace/runs/" + otherRunId)
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"))
                .andExpect(jsonPath("$.message").value("资源不存在"));
        mockMvc.perform(get("/api/trace/runs/999999999")
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"))
                .andExpect(jsonPath("$.message").value("资源不存在"));
    }
}
