package com.zhixing.core.memory;

import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.OwnedTestFixtures;
import com.zhixing.dao.entity.AgentMemory;
import com.zhixing.dao.mapper.AgentMemoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MemoryWriterTest {

    private AgentMemoryMapper mapper;
    private MemoryWriter writer;
    private OwnedSession session;

    @BeforeEach
    void setUp() {
        mapper = mock(AgentMemoryMapper.class);
        writer = new MemoryWriter(mapper);
        session = OwnedTestFixtures.session(77L, 42L);
    }

    @Test
    void add_插入ACTIVE并携带来源会话与属主() {
        writer.apply(List.of(new MemoryOp("ADD", null, "用户偏好深色模式")), session);

        ArgumentCaptor<AgentMemory> captor = ArgumentCaptor.forClass(AgentMemory.class);
        verify(mapper).insert(captor.capture());
        AgentMemory inserted = captor.getValue();
        assertThat(inserted.getId()).isNotNull();
        assertThat(inserted.getStatus()).isEqualTo("ACTIVE");
        assertThat(inserted.getContent()).isEqualTo("用户偏好深色模式");
        assertThat(inserted.getUserId()).isEqualTo(42L);
        assertThat(inserted.getSourceSessionId()).isEqualTo(77L);
    }

    @Test
    void supersede_原子替换且限定同一属主() {
        writer.apply(List.of(new MemoryOp("SUPERSEDE", 12L, "用户偏好浅色模式（修订）")), session);

        verify(mapper).supersedeOwned(eq(12L), anyLong(), eq("用户偏好浅色模式（修订）"), eq(42L), eq(77L));
    }

    @Test
    void retract_仅更新本人ACTIVE目标() {
        writer.apply(List.of(new MemoryOp("RETRACT", 13L, null)), session);

        verify(mapper).retractOwned(13L, 42L);
    }

    @Test
    void 单操作失败不阻断后续() {
        when(mapper.insert(any(AgentMemory.class))).thenThrow(new IllegalStateException("db抖动"));

        writer.apply(List.of(new MemoryOp("ADD", null, "第一条"), new MemoryOp("RETRACT", 13L, null)), session);

        verify(mapper).retractOwned(13L, 42L);
    }
}
