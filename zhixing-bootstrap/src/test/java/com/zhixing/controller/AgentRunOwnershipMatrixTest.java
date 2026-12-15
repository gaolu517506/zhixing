package com.zhixing.controller;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.KbKnowledgeBase;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.KbKnowledgeBaseMapper;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Agent 运行属主矩阵（F-04/F-05/F-07，T9-1 任务书 37 §3.4/§3.5）：listRuns 按发起人
 * 收敛（ADMIN 豁免）；B cancel/confirm A 的 run 得 403 A0006；A 取消自己的 run 正常；
 * B 确认自己的挂起 run 正常续跑（SSE 建立）。LLM 指向不可路由端口 + 短超时：SSE 快速终态。
 */
@SpringBootTest(properties = {
        "zhixing.llm.providers.deepseek.base-url=http://127.0.0.1:1",
        "zhixing.llm.providers.zhipu.base-url=http://127.0.0.1:1",
        "zhixing.llm.chat.timeout-ms=2000",
        "zhixing.llm.chat.first-token-timeout-ms=1000",
        "zhixing.trace.enabled=false"
})
@AutoConfigureMockMvc
class AgentRunOwnershipMatrixTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.zhixing.dao.mapper.AuthUserMapper authUserMapper;

    @Autowired
    private com.zhixing.dao.mapper.AuthSessionMapper authSessionMapper;

    @Autowired
    private AgentRunMapper runMapper;

    @Autowired
    private KbKnowledgeBaseMapper kbMapper;

    private TestAuth.SeededUser userA;

    private TestAuth.SeededUser userB;

    private TestAuth.SeededUser sysadmin;

    private long allKbId;

    private long runningRunAId;

    private long waitingRunAId;

    private long waitingRunBId;

    private final List<TestAuth.SeededUser> seededUsers = new ArrayList<>();

    private final List<Long> runIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        userA = TestAuth.seed(authUserMapper, authSessionMapper, "agent-owner-a-" + tag, "USER");
        userB = TestAuth.seed(authUserMapper, authSessionMapper, "agent-other-b-" + tag, "USER");
        sysadmin = TestAuth.seed(authUserMapper, authSessionMapper, "agent-admin-" + tag, "ADMIN");
        seededUsers.add(userA);
        seededUsers.add(userB);
        seededUsers.add(sysadmin);

        // ALL 库：confirm 的 requireAccess（F-07 属主判定之后的库权限门）可过，
        // 使断言精确落在 run 属主判定上
        KbKnowledgeBase kb = new KbKnowledgeBase();
        allKbId = IdUtil.getSnowflakeNextId();
        kb.setId(allKbId);
        kb.setName("运行属主矩阵-ALL库-" + tag);
        kb.setVisibility("ALL");
        kb.setCreatedAt(LocalDateTime.now());
        kbMapper.insert(kb);

        runningRunAId = seedRun(userA.id(), "RUNNING", null);
        waitingRunAId = seedRun(userA.id(), "WAITING_CONFIRM",
                "{\"toolCallId\":\"call-1\",\"name\":\"get_current_time\",\"arguments\":\"{}\"}");
        waitingRunBId = seedRun(userB.id(), "WAITING_CONFIRM",
                "{\"toolCallId\":\"call-1\",\"name\":\"get_current_time\",\"arguments\":\"{}\"}");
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
        kbMapper.deleteById(allKbId);
    }

    private long seedRun(long userId, String status, String pendingTool) {
        AgentRun run = new AgentRun();
        long id = IdUtil.getSnowflakeNextId();
        run.setId(id);
        run.setSessionId(IdUtil.getSnowflakeNextId());
        run.setKbId(allKbId);
        run.setUserId(userId);
        run.setInput("属主矩阵输入-" + id);
        run.setStatus(status);
        run.setIterations(pendingTool == null ? 0 : 1);
        run.setMessagesSnapshot(pendingTool == null ? null : "[{\"role\":\"user\",\"content\":\"现在几点\"}]");
        run.setPendingTool(pendingTool);
        run.setCreatedAt(LocalDateTime.now());
        run.setUpdatedAt(LocalDateTime.now());
        runMapper.insert(run);
        runIds.add(id);
        return id;
    }

    @Test
    void listRuns_用户只见自己的run() throws Exception {
        long runBId = seedRun(userB.id(), "RUNNING", null);

        String viewA = mockMvc.perform(get("/api/agent/runs")
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn().getResponse().getContentAsString();
        assertThat(viewA).contains(String.valueOf(runningRunAId));
        assertThat(viewA).doesNotContain(String.valueOf(runBId));

        String viewB = mockMvc.perform(get("/api/agent/runs")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(viewB).contains(String.valueOf(runBId));
        assertThat(viewB).doesNotContain(String.valueOf(runningRunAId));
        // F-05 封堵的泄漏面：他人 input 原文不可出现在响应
        assertThat(viewB).doesNotContain("属主矩阵输入-" + runningRunAId);
    }

    @Test
    void listRuns_系统ADMIN全量可见() throws Exception {
        long runBId = seedRun(userB.id(), "RUNNING", null);
        String view = mockMvc.perform(get("/api/agent/runs")
                        .header("Authorization", TestAuth.bearer(sysadmin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(view).contains(String.valueOf(runningRunAId));
        assertThat(view).contains(String.valueOf(runBId));
    }

    @Test
    void cancel_用户B取消A的run_403_A0006且状态不变() throws Exception {
        mockMvc.perform(post("/api/agent/runs/" + runningRunAId + "/cancel")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0006"));
        AgentRun after = runMapper.selectById(runningRunAId);
        assertThat(after.getStatus()).isEqualTo("RUNNING");
    }

    @Test
    void cancel_属主A取消自己的run_置CANCELLED() throws Exception {
        mockMvc.perform(post("/api/agent/runs/" + runningRunAId + "/cancel")
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        assertThat(runMapper.selectById(runningRunAId).getStatus()).isEqualTo("CANCELLED");
    }

    @Test
    void confirm_用户B确认A的挂起run_403_A0006且状态不变() throws Exception {
        mockMvc.perform(post("/api/agent/runs/" + waitingRunAId + "/confirm")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json")
                        .content("{\"approved\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("A0006"));
        // 属主判定在 CAS 之前：状态未被翻走、未被执行
        assertThat(runMapper.selectById(waitingRunAId).getStatus()).isEqualTo("WAITING_CONFIRM");
    }

    @Test
    void confirm_属主B确认自己的挂起run_SSE建立并进入链路() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/agent/runs/" + waitingRunBId + "/confirm")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json")
                        .content("{\"approved\":false}"))
                .andExpect(request().asyncStarted())
                .andReturn();
        result.getAsyncResult(15000);
        mockMvc.perform(asyncDispatch(result)).andExpect(status().isOk());
        // CAS 已占用：状态翻走（引擎无 LLM 快速终态）
        assertThat(runMapper.selectById(waitingRunBId).getStatus()).isNotEqualTo("WAITING_CONFIRM");
    }
}
