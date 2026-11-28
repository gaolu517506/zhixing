package com.zhixing.service;

import com.zhixing.config.AgentProperties;
import com.zhixing.core.agent.AgentRunContext;
import com.zhixing.core.agent.ReActEngine;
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

class AgentServiceHistoryReplayTest {

    private ReActEngine engine;
    private QaMessageMapper messageMapper;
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

        service = new AgentService(engine, mock(com.zhixing.core.agent.ConfirmManager.class),
                mock(com.zhixing.core.agent.ToolRegistry.class), mock(com.zhixing.core.agent.ToolExecutor.class),
                mock(AgentRunMapper.class), contexts, messageMapper,
                new AgentProperties(), Runnable::run,
                mock(com.zhixing.core.memory.LongTermMemoryService.class),
                mock(com.zhixing.infra.trace.TraceRecorder.class),
                mock(PermissionService.class), mock(AuditRecorder.class),
                mock(com.zhixing.core.ownership.UserContextQueries.class));
    }

    private QaMessage message(long id, String role, String content) {
        QaMessage m = new QaMessage();
        m.setId(id);
        m.setSessionId(77L);
        m.setRole(role);
        m.setContent(content);
        return m;
    }

    @Test
    void 历史回放在当前输入之前且当前输入不重复() {
        when(messageMapper.selectList(any())).thenReturn(List.of(
                message(300, "user", "删除演示文档"),
                message(101, "assistant", "已找到该文档，内容是充电注意事项"),
                message(100, "user", "查一下演示文档")));

        AgentRunRequest req = new AgentRunRequest();
        req.setSessionId(77L);
        req.setKbId(9L);
        req.setInput("执行删除");
        service.run(req);

        ArgumentCaptor<AgentRunContext> captor = ArgumentCaptor.forClass(AgentRunContext.class);
        verify(engine).run(captor.capture(), any(), any());
        List<com.zhixing.infra.llm.dto.ChatMessage> messages = captor.getValue().messages();
        assertThat(messages).hasSize(5);
        assertThat(messages.get(0).role()).isEqualTo("system");
        assertThat(messages.get(1).content()).isEqualTo("查一下演示文档");
        assertThat(messages.get(2).content()).isEqualTo("已找到该文档，内容是充电注意事项");
        assertThat(messages.get(3).content()).isEqualTo("删除演示文档");
        assertThat(messages.get(4).content()).isEqualTo("执行删除");
    }

    @Test
    void 首问无历史时仅系统与当前输入() {
        when(messageMapper.selectList(any())).thenReturn(List.of());

        AgentRunRequest req = new AgentRunRequest();
        req.setSessionId(77L);
        req.setKbId(9L);
        req.setInput("你好");
        service.run(req);

        ArgumentCaptor<AgentRunContext> captor = ArgumentCaptor.forClass(AgentRunContext.class);
        verify(engine).run(captor.capture(), any(), any());
        List<com.zhixing.infra.llm.dto.ChatMessage> messages = captor.getValue().messages();
        assertThat(messages).hasSize(2);
        assertThat(messages.get(0).role()).isEqualTo("system");
        assertThat(messages.get(1).content()).isEqualTo("你好");
    }
}
