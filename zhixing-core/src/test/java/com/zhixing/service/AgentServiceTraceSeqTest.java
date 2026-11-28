package com.zhixing.service;

import com.zhixing.config.AgentProperties;
import com.zhixing.core.agent.AgentRunContext;
import com.zhixing.core.agent.ConfirmManager;
import com.zhixing.core.agent.PendingToolCall;
import com.zhixing.core.agent.ReActEngine;
import com.zhixing.core.agent.ToolExecutor;
import com.zhixing.core.agent.ToolRegistry;
import com.zhixing.core.agent.ToolResult;
import com.zhixing.core.ownership.OwnedRun;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.OwnedTestFixtures;
import com.zhixing.core.ownership.UserTurnContexts;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.QaMessageMapper;
import com.zhixing.dao.mapper.TraceNodeMapper;
import com.zhixing.dao.mapper.TraceRunMapper;
import com.zhixing.infra.llm.dto.ToolCall;
import com.zhixing.infra.trace.TraceContext;
import com.zhixing.infra.trace.TraceRecorder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentServiceTraceSeqTest {

    private ReActEngine engine;
    private ToolExecutor toolExecutor;
    private TraceNodeMapper traceNodeMapper;
    private AgentService service;

    @BeforeEach
    void setUp() {
        engine = mock(ReActEngine.class);
        AgentRunMapper runMapper = mock(AgentRunMapper.class);
        ConfirmManager confirmManager = mock(ConfirmManager.class);
        toolExecutor = mock(ToolExecutor.class);
        ToolRegistry toolRegistry = mock(ToolRegistry.class);
        traceNodeMapper = mock(TraceNodeMapper.class);
        TraceRecorder traceRecorder = new TraceRecorder(mock(TraceRunMapper.class), traceNodeMapper,
                new com.zhixing.config.TraceProperties());

        AgentRun suspended = new AgentRun();
        suspended.setId(77L);
        suspended.setSessionId(1L);
        suspended.setUserId(42L);
        suspended.setKbId(9L);
        suspended.setInput("删掉它");
        suspended.setStatus("WAITING_CONFIRM");
        suspended.setIterations(1);
        suspended.setMessagesSnapshot("[]");
        suspended.setPendingTool("{\"toolCallId\":\"call-1\",\"name\":\"delete_document\",\"arguments\":\"{}\"}");
        OwnedSession session = OwnedTestFixtures.session(1L, 42L);
        OwnedRun owned = OwnedTestFixtures.run(session, suspended);
        UserTurnContexts contexts = mock(UserTurnContexts.class);
        when(contexts.requireForControl(77L)).thenReturn(owned);
        when(confirmManager.deserializeMessages("[]")).thenReturn(new ArrayList<>());
        when(confirmManager.deserializePendingTool(any()))
                .thenReturn(new PendingToolCall("call-1", "delete_document", "{}"));
        when(toolRegistry.find("delete_document")).thenReturn(mock(com.zhixing.core.agent.Tool.class));
        when(toolExecutor.execute(any(), any(ToolCall.class), anyLong(), any(), anyInt()))
                .thenReturn(ToolResult.ok("已删除文档"));
        when(runMapper.resumeFromConfirm(77L, 42L)).thenReturn(1);

        service = new AgentService(engine, confirmManager, toolRegistry,
                toolExecutor, runMapper, contexts,
                mock(QaMessageMapper.class), new AgentProperties(), Runnable::run,
                mock(com.zhixing.core.memory.LongTermMemoryService.class),
                traceRecorder, mock(PermissionService.class), mock(AuditRecorder.class),
                mock(com.zhixing.core.ownership.UserContextQueries.class));
    }

    @Test
    void confirm续跑段seq从首段max续起且全程同一TraceContext() {
        doReturn(List.of(3)).when(traceNodeMapper).selectObjs(any());

        service.confirm(77L, true);

        ArgumentCaptor<TraceContext> toolCtx = ArgumentCaptor.forClass(TraceContext.class);
        verify(toolExecutor).execute(any(), any(ToolCall.class), anyLong(), toolCtx.capture(), anyInt());
        assertThat(toolCtx.getValue().seq().get()).isEqualTo(3);
        ArgumentCaptor<AgentRunContext> runCtx = ArgumentCaptor.forClass(AgentRunContext.class);
        verify(engine).run(runCtx.capture(), any(), any());
        assertThat(runCtx.getValue().traceCtx()).isSameAs(toolCtx.getValue());
    }

    @Test
    void 无首段节点的续跑从空计数器起步且拒绝路径同样贯穿() {
        doReturn(List.of()).when(traceNodeMapper).selectObjs(any());

        service.confirm(77L, false);

        ArgumentCaptor<AgentRunContext> runCtx = ArgumentCaptor.forClass(AgentRunContext.class);
        verify(engine).run(runCtx.capture(), any(), any());
        assertThat(runCtx.getValue().traceCtx().seq().get()).isZero();
        assertThat(runCtx.getValue().traceCtx().nextSeq()).isEqualTo(1);
    }
}
