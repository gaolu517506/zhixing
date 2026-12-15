package com.zhixing.controller;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.TestAuth;
import com.zhixing.dao.entity.KbKnowledgeBase;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.mapper.KbKnowledgeBaseMapper;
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

/**
 * QA 会话属主矩阵（F-01/F-02，T9-1 任务书 37 §3.1/§3.2）：用户 A 建会话后——
 * 用户 B 列表不可见、B 读 A 会话消息得 SESSION_NOT_FOUND（防枚举：与不存在同码同文案）、
 * A 自身可见、系统 ADMIN 全量可见；B 向 A 的 sessionId 提交 streamQa / agent run
 * 均被 SESSION_NOT_FOUND 拒绝且 A 的会话内容零变化。
 */
@SpringBootTest(properties = {
        "zhixing.llm.providers.deepseek.base-url=http://127.0.0.1:1",
        "zhixing.llm.providers.zhipu.base-url=http://127.0.0.1:1",
        "zhixing.llm.chat.timeout-ms=2000",
        "zhixing.llm.chat.first-token-timeout-ms=1000",
        "zhixing.trace.enabled=false"
})
@AutoConfigureMockMvc
class QaSessionOwnershipMatrixTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private com.zhixing.dao.mapper.AuthUserMapper authUserMapper;

    @Autowired
    private com.zhixing.dao.mapper.AuthSessionMapper authSessionMapper;

    @Autowired
    private KbKnowledgeBaseMapper kbMapper;

    @Autowired
    private QaSessionMapper sessionMapper;

    @Autowired
    private QaMessageMapper messageMapper;

    private TestAuth.SeededUser userA;

    private TestAuth.SeededUser userB;

    private TestAuth.SeededUser sysadmin;

    private long allKbId;

    private long sessionAId;

    private final List<TestAuth.SeededUser> seededUsers = new ArrayList<>();

    private final List<Long> sessionIds = new ArrayList<>();

    @BeforeEach
    void seed() {
        String tag = String.valueOf(System.nanoTime());
        userA = TestAuth.seed(authUserMapper, authSessionMapper, "qa-owner-a-" + tag, "USER");
        userB = TestAuth.seed(authUserMapper, authSessionMapper, "qa-other-b-" + tag, "USER");
        sysadmin = TestAuth.seed(authUserMapper, authSessionMapper, "qa-admin-" + tag, "ADMIN");
        seededUsers.add(userA);
        seededUsers.add(userB);
        seededUsers.add(sysadmin);

        // ALL 库：B 提交 streamQa/agent run 须先过库权限（requireAccess），ALL 即可过，
        // 使断言精确落在会话属主判定上
        KbKnowledgeBase kb = new KbKnowledgeBase();
        allKbId = IdUtil.getSnowflakeNextId();
        kb.setId(allKbId);
        kb.setName("属主矩阵-ALL库-" + tag);
        kb.setVisibility("ALL");
        kb.setCreatedAt(LocalDateTime.now());
        kbMapper.insert(kb);

        sessionAId = seedSession(userA.id(), "A的会话-" + tag);
    }

    @AfterEach
    void cleanup() {
        for (TestAuth.SeededUser u : seededUsers) {
            TestAuth.cleanup(authUserMapper, authSessionMapper, u);
        }
        seededUsers.clear();
        for (Long sessionId : sessionIds) {
            messageMapper.delete(new LambdaQueryWrapper<QaMessage>().eq(QaMessage::getSessionId, sessionId));
            sessionMapper.deleteById(sessionId);
        }
        sessionIds.clear();
        kbMapper.deleteById(allKbId);
    }

    private long seedSession(long userId, String title) {
        QaSession session = new QaSession();
        long id = IdUtil.getSnowflakeNextId();
        session.setId(id);
        session.setUserId(userId);
        session.setTitle(title);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);
        sessionIds.add(id);
        seedMessage(id, "user", "属主矩阵消息-" + title);
        return id;
    }

    private void seedMessage(long sessionId, String role, String content) {
        QaMessage message = new QaMessage();
        message.setId(IdUtil.getSnowflakeNextId());
        message.setSessionId(sessionId);
        message.setRole(role);
        message.setContent(content);
        message.setEngine("workflow");
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);
    }

    private long messageCount(long sessionId) {
        return messageMapper.selectCount(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, sessionId));
    }

    @Test
    void 列表_用户只见自己的会话() throws Exception {
        long sessionBId = seedSession(userB.id(), "B的会话-" + System.nanoTime());

        String viewA = mockMvc.perform(get("/api/sessions")
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn().getResponse().getContentAsString();
        assertThat(viewA).contains(String.valueOf(sessionAId));
        assertThat(viewA).doesNotContain(String.valueOf(sessionBId));

        String viewB = mockMvc.perform(get("/api/sessions")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(viewB).contains(String.valueOf(sessionBId));
        assertThat(viewB).doesNotContain(String.valueOf(sessionAId));
    }

    @Test
    void 列表_系统ADMIN全量可见() throws Exception {
        long sessionBId = seedSession(userB.id(), "B的会话-" + System.nanoTime());
        String view = mockMvc.perform(get("/api/sessions")
                        .header("Authorization", TestAuth.bearer(sysadmin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(view).contains(String.valueOf(sessionAId));
        assertThat(view).contains(String.valueOf(sessionBId));
    }

    @Test
    void 消息_属主A可读_用户B得SESSION_NOT_FOUND() throws Exception {
        mockMvc.perform(get("/api/sessions/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(userA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.length()").value(1));

        // B 读 A 的会话：与「不存在」同码同文案（防枚举，不泄露存在性）
        mockMvc.perform(get("/api/sessions/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"))
                .andExpect(jsonPath("$.message").value("会话不存在"));

        // ADMIN 豁免：可读任意会话
        mockMvc.perform(get("/api/sessions/" + sessionAId + "/messages")
                        .header("Authorization", TestAuth.bearer(sysadmin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }

    @Test
    void streamQa_用户B向A的会话注入_SESSION_NOT_FOUND且A会话零变化() throws Exception {
        long before = messageCount(sessionAId);
        mockMvc.perform(post("/api/qa/stream")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json")
                        .content("{\"kbId\":" + allKbId + ",\"sessionId\":" + sessionAId
                                + ",\"question\":\"注入内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"));
        assertThat(messageCount(sessionAId)).isEqualTo(before);
    }

    @Test
    void agentRun_用户B向A的会话注入_SESSION_NOT_FOUND且A会话零变化() throws Exception {
        long before = messageCount(sessionAId);
        mockMvc.perform(post("/api/agent/run")
                        .header("Authorization", TestAuth.bearer(userB))
                        .contentType("application/json")
                        .content("{\"kbId\":" + allKbId + ",\"sessionId\":" + sessionAId
                                + ",\"input\":\"注入内容\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"));
        assertThat(messageCount(sessionAId)).isEqualTo(before);
    }

    @Test
    void 消息_会话不存在与非属主同一文案() throws Exception {
        // 防枚举对照：真实不存在的会话与他人的会话，业务码与文案完全一致
        mockMvc.perform(get("/api/sessions/999999999999/messages")
                        .header("Authorization", TestAuth.bearer(userB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("Q2001"))
                .andExpect(jsonPath("$.message").value("会话不存在"));
    }
}
