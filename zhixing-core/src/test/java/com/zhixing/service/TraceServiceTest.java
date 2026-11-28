package com.zhixing.service;

import com.zhixing.common.BusinessException;
import com.zhixing.common.ErrorCode;
import com.zhixing.core.ownership.OperationsContextQueries;
import com.zhixing.core.ownership.UserContextQueries;
import com.zhixing.dao.entity.TraceNode;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.TraceNodeMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TraceServiceTest {

    private UserContextQueries userQueries;
    private OperationsContextQueries operationsQueries;
    private TraceNodeMapper nodeMapper;
    private TraceService service;

    @BeforeEach
    void setUp() {
        userQueries = mock(UserContextQueries.class);
        operationsQueries = mock(OperationsContextQueries.class);
        nodeMapper = mock(TraceNodeMapper.class);
        service = new TraceService(userQueries, operationsQueries, nodeMapper);
    }

    private TraceRun run(long id) {
        TraceRun run = new TraceRun();
        run.setId(id);
        run.setBizType("QA");
        run.setBizId(77L);
        run.setStatus("COMPLETED");
        run.setCreatedAt(LocalDateTime.now());
        return run;
    }

    private TraceNode node() {
        TraceNode node = new TraceNode();
        node.setRunId(5L);
        node.setSeq(1);
        node.setName("llm_chat");
        node.setStatus("SUCCESS");
        node.setInput("prompt-with-memory");
        node.setOutput("answer");
        return node;
    }

    @Test
    void 用户详情_本人可见节点预览() {
        when(userQueries.trace(5L)).thenReturn(run(5L));
        when(nodeMapper.selectList(any())).thenReturn(List.of(node()));

        TraceService.TraceRunDetail detail = service.getRunDetail(5L);

        assertThat(detail.run().id()).isEqualTo(5L);
        assertThat(detail.nodes().get(0).input()).isEqualTo("prompt-with-memory");
        assertThat(detail.nodes().get(0).output()).isEqualTo("answer");
    }

    @Test
    void 用户详情_非属主与不存在都使用A0004() {
        when(userQueries.trace(5L)).thenThrow(new BusinessException(ErrorCode.NOT_FOUND));
        when(userQueries.trace(404L)).thenThrow(new BusinessException(ErrorCode.NOT_FOUND));

        assertThatThrownBy(() -> service.getRunDetail(5L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("资源不存在");
        assertThatThrownBy(() -> service.getRunDetail(404L))
                .isInstanceOf(BusinessException.class)
                .hasMessage("资源不存在");
    }

    @Test
    void 用户入口不调用ADMIN运维查询() {
        when(userQueries.trace(5L)).thenReturn(run(5L));
        when(nodeMapper.selectList(any())).thenReturn(List.of());

        service.getRunDetail(5L);

        verify(operationsQueries, never()).trace(5L);
    }

    @Test
    void 运维详情_保留元数据但屏蔽原始载荷() {
        when(operationsQueries.trace(5L)).thenReturn(run(5L));
        when(nodeMapper.selectList(any())).thenReturn(List.of(node()));

        TraceService.TraceRunDetail detail = service.getOperationsRunDetail(5L);

        assertThat(detail.nodes().get(0).name()).isEqualTo("llm_chat");
        assertThat(detail.nodes().get(0).input()).isNull();
        assertThat(detail.nodes().get(0).output()).isNull();
    }

    @Test
    void 用户列表_分页与总数都走本人查询() {
        when(userQueries.traces("QA", 20, 0)).thenReturn(List.of(run(5L)));
        when(userQueries.countTraces("QA")).thenReturn(1L);

        TraceService.TraceRunPage page = service.listRuns("QA", 1, 20);

        assertThat(page.items()).hasSize(1);
        assertThat(page.total()).isEqualTo(1L);
        verify(operationsQueries, never()).traces(any(), any(Integer.class), any(Long.class));
    }
}
