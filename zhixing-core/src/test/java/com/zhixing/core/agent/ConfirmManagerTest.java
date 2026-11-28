package com.zhixing.core.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.infra.llm.dto.ChatMessage;
import com.zhixing.infra.llm.dto.ToolCall;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** 挂起快照与反序列化；Run 归属和恢复资格由 ownership seam 与 AgentService 负责。 */
class ConfirmManagerTest {

    private AgentRunMapper runMapper;
    private ConfirmManager manager;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        runMapper = mock(AgentRunMapper.class);
        manager = new ConfirmManager(runMapper, objectMapper);
    }

    @Test
    void 挂起_快照全量messages与pending_tool落库且状态WAITING_CONFIRM() {
        List<ChatMessage> messages = List.of(
                ChatMessage.system("系统规则"),
                ChatMessage.user("把 K80 那篇删了"),
                ChatMessage.assistantWithToolCalls(
                        List.of(new ToolCall("call-d", "delete_document", "{\"documentId\":123}"))));
        ToolCall pending = messages.get(2).toolCalls().get(0);

        manager.suspend(1L, messages, pending, 3);

        ArgumentCaptor<AgentRun> captor = ArgumentCaptor.forClass(AgentRun.class);
        verify(runMapper).updateById(captor.capture());
        AgentRun patch = captor.getValue();
        assertThat(patch.getId()).isEqualTo(1L);
        assertThat(patch.getStatus()).isEqualTo("WAITING_CONFIRM");
        assertThat(patch.getIterations()).isEqualTo(3);

        List<ChatMessage> restored = manager.deserializeMessages(patch.getMessagesSnapshot());
        assertThat(restored).hasSize(3);
        assertThat(restored.get(2).role()).isEqualTo("assistant");
        assertThat(restored.get(2).toolCalls()).hasSize(1);
        assertThat(restored.get(2).toolCalls().get(0).name()).isEqualTo("delete_document");
        assertThat(restored.get(2).toolCalls().get(0).arguments()).isEqualTo("{\"documentId\":123}");
        assertThat(manager.deserializePendingTool(patch.getPendingTool()))
                .isEqualTo(new PendingToolCall("call-d", "delete_document", "{\"documentId\":123}"));
    }

    @Test
    void 损坏快照_明确失败且不吞异常() {
        assertThatThrownBy(() -> manager.deserializeMessages("not-json"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("反序列化失败");
    }
}
