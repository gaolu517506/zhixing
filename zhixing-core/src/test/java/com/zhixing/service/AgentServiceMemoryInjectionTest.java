package com.zhixing.service;

import com.zhixing.config.AgentProperties;
import com.zhixing.core.agent.AgentCancellation;
import com.zhixing.core.agent.AgentRunContext;
import com.zhixing.core.agent.ConfirmManager;
import com.zhixing.core.agent.ReActEngine;
import com.zhixing.core.agent.ToolExecutor;
import com.zhixing.core.agent.ToolRegistry;
import com.zhixing.core.ownership.OwnedRun;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.OwnedTestFixtures;
import com.zhixing.core.ownership.UserTurnContexts;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.QaMessageMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentServiceMemoryInjectionTest {

    private ReActEngine engine;
    private QaMessageMapper messageMapper;
    private com.zhixing.core.memory.LongTermMemoryService longTermMemory;
    private AgentService service;
    private OwnedSession session;

    @AfterEach
    void clearAuth() {
        com.zhixing.common.auth.AuthContext.clear();
    }

    @BeforeEach
    void setUp() {
        com.zhixing.common.auth.AuthContext.set(
                new com.zhixing.common.auth.CurrentUser(1L, "tester", "USER", com.zhixing.common.auth.AuthChannel.WEB));
        engine = mock(ReActEngine.class);
        messageMapper = mock(QaMessageMapper.class);
        longTermMemory = mock(com.zhixing.core.memory.LongTermMemoryService.class);
        session = OwnedTestFixtures.session(77L, 1L);
        AgentRun snapshot = new AgentRun();
        snapshot.setId(88L);
        snapshot.setSessionId(77L);
        snapshot.setUserId(1L);
        snapshot.setKbId(9L);
        snapshot.setStatus("RUNNING");
        OwnedRun ownedRun = OwnedTestFixtures.run(session, snapshot);
        UserTurnContexts contexts = mock(UserTurnContexts.class);
        when(contexts.requireForAppend(77L)).thenReturn(session);
        when(contexts.createRun(eq(session), eq(9L), anyString())).thenReturn(ownedRun);
        service = new AgentService(engine, mock(ConfirmManager.class), mock(ToolRegistry.class),
                mock(ToolExecutor.class), mock(AgentRunMapper.class), contexts,
                messageMapper, new AgentProperties(), Runnable::run, longTermMemory,
                mock(com.zhixing.infra.trace.TraceRecorder.class),
                mock(PermissionService.class), mock(AuditRecorder.class),
                mock(com.zhixing.core.ownership.UserContextQueries.class));
    }

    private AgentRunRequest request() {
        AgentRunRequest req = new AgentRunRequest();
        req.setSessionId(77L);
        req.setKbId(9L);
        req.setInput("帮我把 K80 那篇文档删掉");
        return req;
    }

    private List<com.zhixing.infra.llm.dto.ChatMessage> capturedMessages() {
        ArgumentCaptor<AgentRunContext> ctx = ArgumentCaptor.forClass(AgentRunContext.class);
        verify(engine).run(ctx.capture(), any(AgentCancellation.class), any());
        return ctx.getValue().messages();
    }

    @Test
    void 有长期记忆_独立user消息紧跟system() {
        when(longTermMemory.injectionBlock(session)).thenReturn("【已知用户偏好】\n- 用户偏好深色模式");
        when(messageMapper.insert(any(QaMessage.class))).thenReturn(1);

        service.run(request());

        var messages = capturedMessages();
        assertThat(messages).hasSize(3);
        assertThat(messages.get(0).role()).isEqualTo("system");
        assertThat(messages.get(0).content()).doesNotContain("【已知用户偏好】");
        assertThat(messages.get(1).role()).isEqualTo("user");
        assertThat(messages.get(1).content()).isEqualTo("【已知用户偏好】\n- 用户偏好深色模式");
        assertThat(messages.get(2).content()).isEqualTo("帮我把 K80 那篇文档删掉");
        verify(longTermMemory).arbitrateQuietlyAsync(org.mockito.ArgumentMatchers.same(session),
                org.mockito.ArgumentMatchers.eq("帮我把 K80 那篇文档删掉"), any());
    }

    @Test
    void 无长期记忆_system为原文不加块() {
        when(messageMapper.insert(any(QaMessage.class))).thenReturn(1);

        service.run(request());

        var messages = capturedMessages();
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).role()).isEqualTo("system");
        assertThat(messages.get(0).content()).doesNotContain("【已知用户偏好】");
        assertThat(messages.get(1).content()).isEqualTo("帮我把 K80 那篇文档删掉");
    }

    @Test
    void 有会话历史_消息序为system记忆历史当前输入() {
        when(longTermMemory.injectionBlock(session)).thenReturn("【已知用户偏好】\n- 偏好简洁回答");
        QaMessage olderUser = new QaMessage();
        olderUser.setRole("user");
        olderUser.setContent("知识库里有没有 K80 电池的信息？");
        QaMessage olderAssistant = new QaMessage();
        olderAssistant.setRole("assistant");
        olderAssistant.setContent("有，K80 那篇文档提到…");
        when(messageMapper.selectList(any())).thenReturn(List.of(olderAssistant, olderUser));
        when(messageMapper.insert(any(QaMessage.class))).thenReturn(1);

        service.run(request());

        var messages = capturedMessages();
        assertThat(messages).hasSize(5);
        assertThat(messages.get(0).role()).isEqualTo("system");
        assertThat(messages.get(1).content()).startsWith("【已知用户偏好】");
        assertThat(messages.get(2).content()).isEqualTo("知识库里有没有 K80 电池的信息？");
        assertThat(messages.get(3).role()).isEqualTo("assistant");
        assertThat(messages.get(4).content()).isEqualTo("帮我把 K80 那篇文档删掉");
    }
}
