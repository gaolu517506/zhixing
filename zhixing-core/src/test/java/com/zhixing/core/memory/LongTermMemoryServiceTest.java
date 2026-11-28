package com.zhixing.core.memory;

import com.zhixing.config.MemoryProperties;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.OwnedTestFixtures;
import com.zhixing.dao.entity.AgentMemory;
import com.zhixing.dao.mapper.AgentMemoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.Executor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LongTermMemoryServiceTest {

    private MemoryArbiter arbiter;
    private MemoryWriter writer;
    private AgentMemoryMapper memoryMapper;
    private MemoryProperties props;
    private Executor memoryPool;
    private LongTermMemoryService service;
    private OwnedSession session;

    private static AgentMemory mem(long id, String content, long userId) {
        AgentMemory m = new AgentMemory();
        m.setId(id);
        m.setContent(content);
        m.setStatus("ACTIVE");
        m.setUserId(userId);
        return m;
    }

    @BeforeEach
    void setUp() {
        arbiter = mock(MemoryArbiter.class);
        writer = mock(MemoryWriter.class);
        memoryMapper = mock(AgentMemoryMapper.class);
        props = new MemoryProperties();
        props.getLongTerm().setEnabled(true);
        memoryPool = Runnable::run;
        service = new LongTermMemoryService(arbiter, writer, memoryMapper, props, memoryPool);
        session = OwnedTestFixtures.session(77L, 42L);
    }

    @Test
    void 注入块_逐条拼装且只读本人() {
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(
                List.of(mem(1L, "偏好A", 42L), mem(2L, "偏好B", 42L)));

        assertThat(service.injectionBlock(session)).isEqualTo("【已知用户偏好】\n- 偏好A\n- 偏好B");
        verify(memoryMapper).selectActiveByUser(42L, 20);
    }

    @Test
    void 注入块_超2000字符截断() {
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(List.of(mem(1L, "长".repeat(3000), 42L)));

        assertThat(service.injectionBlock(session)).isNotNull().hasSize(2000);
    }

    @Test
    void 无ACTIVE记忆_返回null() {
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(List.of());

        assertThat(service.injectionBlock(session)).isNull();
    }

    @Test
    void 默认关闭_注入与仲裁均零查询零提交() {
        MemoryProperties defaults = new MemoryProperties();
        Executor neverPool = task -> {
            throw new AssertionError("默认关闭不应提交任务");
        };
        LongTermMemoryService guarded = new LongTermMemoryService(arbiter, writer, memoryMapper, defaults, neverPool);

        assertThat(guarded.injectionBlock(session)).isNull();
        guarded.arbitrateQuietlyAsync(session, "问题", "回答");
        verify(memoryMapper, never()).selectActiveByUser(any(), any(Integer.class));
        verify(arbiter, never()).arbitrate(anyList(), anyList());
    }

    @Test
    void 触发_异步任务内完成仲裁与落库() {
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(List.of(mem(12L, "旧偏好", 42L)));
        when(arbiter.arbitrate(anyList(), anyList())).thenReturn(List.of(new MemoryOp("ADD", null, "新事实")));

        service.arbitrateQuietlyAsync(session, "问题", "回答");

        verify(arbiter).arbitrate(anyList(), anyList());
        verify(writer).apply(org.mockito.ArgumentMatchers.argThat(
                        ops -> ops.size() == 1 && "ADD".equals(ops.get(0).action())),
                same(session));
    }

    @Test
    void 触发_开关关闭_零提交零查询() {
        props.getLongTerm().setEnabled(false);
        Executor neverPool = task -> {
            throw new AssertionError("开关关闭不应提交任务");
        };
        LongTermMemoryService guarded = new LongTermMemoryService(arbiter, writer, memoryMapper, props, neverPool);

        guarded.arbitrateQuietlyAsync(session, "问题", "回答");

        verify(arbiter, never()).arbitrate(anyList(), anyList());
        verify(memoryMapper, never()).selectActiveByUser(any(), any(Integer.class));
    }

    @Test
    void 触发_仲裁任务内异常_静默不外泄() {
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(List.of());
        when(arbiter.arbitrate(anyList(), anyList())).thenThrow(new IllegalStateException("llm down"));

        assertThatCode(() -> service.arbitrateQuietlyAsync(session, "问题", "回答"))
                .doesNotThrowAnyException();
        verify(writer, never()).apply(anyList(), any());
    }

    @Test
    void 触发_异步线程身份被清空或替换_仍使用提交时捕获的userId() {
        Executor identityHostilePool = task -> {
            // 模拟 QA-pool / memory-pool 无请求身份，或外层已切换成他人身份
            com.zhixing.common.auth.AuthContext.clear();
            com.zhixing.common.auth.AuthContext.set(new com.zhixing.common.auth.CurrentUser(
                    999L, "intruder", "USER", com.zhixing.common.auth.AuthChannel.WEB));
            try {
                task.run();
            } finally {
                com.zhixing.common.auth.AuthContext.clear();
            }
        };
        LongTermMemoryService async = new LongTermMemoryService(arbiter, writer, memoryMapper, props, identityHostilePool);
        when(memoryMapper.selectActiveByUser(42L, 20)).thenReturn(List.of());
        when(arbiter.arbitrate(anyList(), anyList())).thenReturn(List.of(new MemoryOp("ADD", null, "事实")));

        async.arbitrateQuietlyAsync(session, "问题", "回答");

        verify(memoryMapper).selectActiveByUser(42L, 20);
        verify(memoryMapper, never()).selectActiveByUser(eq(999L), any(Integer.class));
        verify(writer).apply(anyList(), same(session));
    }

    @Test
    void 触发_池拒绝提交_静默不外泄() {
        Executor rejectingPool = task -> {
            throw new IllegalStateException("queue full");
        };
        LongTermMemoryService rejecting = new LongTermMemoryService(arbiter, writer, memoryMapper, props, rejectingPool);

        assertThatCode(() -> rejecting.arbitrateQuietlyAsync(session, "问题", "回答"))
                .doesNotThrowAnyException();
        verify(arbiter, never()).arbitrate(anyList(), anyList());
    }
}
