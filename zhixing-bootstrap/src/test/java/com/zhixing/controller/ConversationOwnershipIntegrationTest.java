package com.zhixing.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.AuthSessionMapper;
import com.zhixing.dao.mapper.AuthUserMapper;
import com.zhixing.dao.mapper.QaMessageMapper;
import com.zhixing.dao.mapper.QaSessionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ConversationOwnershipIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private QaSessionMapper sessionMapper;
    @Autowired
    private QaMessageMapper messageMapper;
    @Autowired
    private AgentRunMapper runMapper;
    @Autowired
    private AuthUserMapper authUserMapper;
    @Autowired
    private AuthSessionMapper authSessionMapper;

    private TestAuth.SeededUser userA;
    private TestAuth.SeededUser userB;
    private TestAuth.SeededUser admin;
    private long sessionAId;
    private long runAId;
    private final List<TestAuth.SeededUser> seededUsers = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        userA = TestAuth.seed(authUserMapper, authSessionMapper, "owner-a-" + tag, "USER");
        userB = TestAuth.seed(authUserMapper, authSessionMapper, "owner-b-" + tag, "USER");
        admin = TestAuth.seed(authUserMapper, authSessionMapper, "owner-admin-" + tag, "ADMIN");
        seededUsers.addAll(List.of(userA, userB, admin));

        QaSession session = new QaSession();
        session.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        session.setTitle("A-private");
        session.setUserId(userA.id());
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        sessionAId = session.getId();

        QaMessage message = new QaMessage();
        message.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        message.setSessionId(sessionAId);
        message.setRole("user");
        message.setContent("secret-A");
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);

        AgentRun run = new AgentRun();
        run.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        run.setSessionId(sessionAId);
        run.setUserId(userA.id());
        run.setInput("run-A");
        run.setStatus("WAITING_CONFIRM");
        run.setMessagesSnapshot("[{\"role\":\"user\",\"content\":\"memory-copy\"}]");
        run.setPendingTool("{}");
        run.setCreatedAt(LocalDateTime.now());
        run.setUpdatedAt(LocalDateTime.now());
        runMapper.insert(run);
        runAId = run.getId();
    }

    @AfterEach
    void cleanup() {
        runMapper.deleteById(runAId);
        messageMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, sessionAId));
        sessionMapper.deleteById(sessionAId);
        for (TestAuth.SeededUser user : seededUsers) {
            TestAuth.cleanup(authUserMapper, authSessionMapper, user);
        }
        seededUsers.clear();
    }

    @Test
    void 会话与Run列表仅本人且他人消息和不存在统一Q2001() throws Exception {
        String sessionsB = mockMvc.perform(get("/api/sessions").header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(sessionsB).doesNotContain(String.valueOf(sessionAId));

        mockMvc.perform(get("/api/sessions/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"))
                .andExpect(jsonPath("$.message").value("会话不存在"));
        mockMvc.perform(get("/api/sessions/999999999/messages")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"))
                .andExpect(jsonPath("$.message").value("会话不存在"));

        String runsB = mockMvc.perform(get("/api/agent/runs").header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(runsB).doesNotContain(String.valueOf(runAId));
    }

    @Test
    void 跨用户confirmCancel与不存在统一A0004且状态不变() throws Exception {
        mockMvc.perform(post("/api/agent/runs/" + runAId + "/confirm")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json").content("{\"approved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"))
                .andExpect(jsonPath("$.message").value("资源不存在"));
        mockMvc.perform(post("/api/agent/runs/999999999/confirm")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json").content("{\"approved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"))
                .andExpect(jsonPath("$.message").value("资源不存在"));
        mockMvc.perform(post("/api/agent/runs/" + runAId + "/cancel")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"));
        mockMvc.perform(post("/api/agent/runs/999999999/cancel")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("A0004"));

        assertThat(runMapper.selectById(runAId).getStatus()).isEqualTo("WAITING_CONFIRM");
        assertThat(runMapper.selectById(runAId).getPendingTool()).isEqualTo("{}");
    }

    @Test
    void ADMIN用户入口仅本人_运维可读消息但Run快照不外发() throws Exception {
        String adminSessions = mockMvc.perform(get("/api/sessions").header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(adminSessions).doesNotContain(String.valueOf(sessionAId));
        mockMvc.perform(get("/api/sessions/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"));

        String messages = mockMvc.perform(get("/api/admin/conversations/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn().getResponse().getContentAsString();
        JsonNode body = objectMapper.readTree(messages);
        assertThat(body.path("data").toString()).contains("secret-A");

        mockMvc.perform(get("/api/admin/agent-runs/" + runAId)
                        .header("Authorization", TestAuth.bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(String.valueOf(runAId)))
                .andExpect(jsonPath("$.data.messagesSnapshot").doesNotExist())
                .andExpect(jsonPath("$.data.pendingTool").doesNotExist());
    }
}
