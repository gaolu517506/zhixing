package com.zhixing.controller;

import cn.hutool.core.util.IdUtil;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.QaSessionMapper;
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

/**
 * Trace run 列表属主收敛（F-06，T9-1 任务书 37 §3.6）：镜像详情端点既有口径
 * （bizId → qa_session.user_id，本人或系统 ADMIN）——用户 A/B 各产生 trace run 后
 * 列表互不可见对方；系统 ADMIN 全量可见；total 与可见集同口径。
 */
@SpringBootTest
@AutoConfigureMockMvc
class TraceListOwnershipTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.zhixing.dao.mapper.AuthUserMapper authUserMapper;

    @Autowired
    private com.zhixing.dao.mapper.AuthSessionMapper authSessionMapper;

    @Autowired
    private QaSessionMapper sessionMapper;

    @Autowired
    private TraceRunMapper runMapper;

    private TestAuth.SeededUser userA;

    private TestAuth.SeededUser userB;

    private TestAuth.SeededUser sysadmin;

    private long sessionAId;

    private long sessionBId;

    private long runAId;

    private long runBId;

    private final List<TestAuth.SeededUser> seededUsers = new ArrayList<>();

    private final List<Long> sessionIds = new ArrayList<>();

    private final List<Long> runIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        userA = TestAuth.seed(authUserMapper, authSessionMapper, "trace-own-a-" + tag, "USER");
        userB = TestAuth.seed(authUserMapper, authSessionMapper, "trace-own-b-" + tag, "USER");
        sysadmin = TestAuth.seed(authUserMapper, authSessionMapper, "trace-own-admin-" + tag, "ADMIN");
        seededUsers.add(userA);
        seededUsers.add(userB);
        seededUsers.add(sysadmin);

        sessionAId = seedSession(userA.id());
        sessionBId = seedSession(userB.id());
        runAId = seedRun("QA", sessionAId);
        runBId = seedRun("QA", sessionBId);
    }

    @AfterEach
    void cleanup() {
        for (TestAuth.SeededUser u : seededUsers) {
            TestAuth.cleanup(authUserMapper, authSessionMapper, u);
        }
        seededUsers.clear();
        for (Long runId : runIds) {
            runMapper.deleteById(runId);
        }
        runIds.clear();
        for (Long sessionId : sessionIds) {
            sessionMapper.deleteById(sessionId);
        }
        sessionIds.clear();
    }

    private long seedSession(long userId) {
        QaSession session = new QaSession();
        long id = IdUtil.getSnowflakeNextId();
        session.setId(id);
        session.setUserId(userId);
        session.setTitle("trace属主-" + id);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        sessionIds.add(id);
        return id;
    }

    private long seedRun(String bizType, long bizId) {
        TraceRun run = new TraceRun();
        long id = IdUtil.getSnowflakeNextId();
        run.setId(id);
        run.setBizType(bizType);
        run.setBizId(bizId);
        run.setStatus("COMPLETED");
        run.setTotalCostMs(1L);
        run.setCreatedAt(LocalDateTime.now());
        runMapper.insert(run);
        runIds.add(id);
        return id;
    }

    private List<String> listRunIds(String bearer) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trace/runs")
                        .param("bizType", "QA").param("page", "1").param("size", "100")
                        .header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        List<String> ids = new ArrayList<>();
        com.fasterxml.jackson.databind.JsonNode items = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString()).path("data").path("items");
        items.forEach(n -> ids.add(n.path("id").asText()));
        return ids;
    }

    @Test
    void 列表_用户互不可见对方的run() throws Exception {
        List<String> viewA = listRunIds(TestAuth.bearer(userA));
        assertThat(viewA).contains(String.valueOf(runAId));
        assertThat(viewA).doesNotContain(String.valueOf(runBId));

        List<String> viewB = listRunIds(TestAuth.bearer(userB));
        assertThat(viewB).contains(String.valueOf(runBId));
        assertThat(viewB).doesNotContain(String.valueOf(runAId));
    }

    @Test
    void 列表_系统ADMIN全量可见() throws Exception {
        List<String> view = listRunIds(TestAuth.bearer(sysadmin));
        assertThat(view).contains(String.valueOf(runAId));
        assertThat(view).contains(String.valueOf(runBId));
    }

    @Test
    void 列表_非属主详情仍拒绝_列表与详情同口径() throws Exception {
        // 详情既有门禁回归：A 可读自己的、不可读 B 的（A0006）
        mockMvc.perform(get("/api/trace/runs/" + runAId)
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        mockMvc.perform(get("/api/trace/runs/" + runBId)
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0006"));
    }

    @Test
    void 列表_total与可见集同口径() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/trace/runs")
                        .param("bizType", "QA").param("page", "1").param("size", "1")
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andReturn();
        com.fasterxml.jackson.databind.JsonNode page = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString()).path("data");
        // A 只有一个可见 run：size=1 单页且 total=1（不会因他人 run 虚增）
        assertThat(page.path("items").size()).isEqualTo(1);
        assertThat(page.path("total").asLong()).isEqualTo(1);
    }
}
