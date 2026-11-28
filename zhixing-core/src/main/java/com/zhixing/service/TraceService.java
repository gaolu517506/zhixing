package com.zhixing.service;

import com.zhixing.core.ownership.OperationsContextQueries;
import com.zhixing.core.ownership.UserContextQueries;
import com.zhixing.dao.entity.TraceNode;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.TraceNodeMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/** 用户本人 Trace 与独立 ADMIN 运维 Trace 的查询投影。 */
@Service
public class TraceService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final int NODE_TEXT_PREVIEW = 200;
    private static final String TRUNCATED_SUFFIX = "…(truncated)";

    private final UserContextQueries userQueries;
    private final OperationsContextQueries operationsQueries;
    private final TraceNodeMapper nodeMapper;

    public TraceService(UserContextQueries userQueries, OperationsContextQueries operationsQueries,
                        TraceNodeMapper nodeMapper) {
        this.userQueries = userQueries;
        this.operationsQueries = operationsQueries;
        this.nodeMapper = nodeMapper;
    }

    /** 用户入口：ADMIN 同样仅本人；他人、不存在、未归属均由 ownership seam 返回 A0004。 */
    public TraceRunDetail getRunDetail(long id) {
        return detail(userQueries.trace(id), true);
    }

    public TraceRunPage listRuns(String bizType, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        long offset = (long) (safePage - 1) * safeSize;
        List<TraceRunItem> items = userQueries.traces(bizType, safeSize, offset)
                .stream().map(TraceRunItem::of).toList();
        long total = userQueries.countTraces(bizType);
        return new TraceRunPage(items, total, safePage, safeSize);
    }

    /** 独立运维入口：可核查未归属数据，但原始 input/output 一律不外发。 */
    public TraceRunDetail getOperationsRunDetail(long id) {
        return detail(operationsQueries.trace(id), false);
    }

    public TraceRunPage listOperationsRuns(String bizType, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        long offset = (long) (safePage - 1) * safeSize;
        List<TraceRunItem> items = operationsQueries.traces(bizType, safeSize, offset)
                .stream().map(TraceRunItem::of).toList();
        long total = operationsQueries.countTraces(bizType);
        return new TraceRunPage(items, total, safePage, safeSize);
    }

    private TraceRunDetail detail(TraceRun run, boolean includePayload) {
        List<TraceNodeItem> nodes = nodeMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<TraceNode>()
                        .eq(TraceNode::getRunId, run.getId())
                        .orderByAsc(TraceNode::getSeq))
                .stream().map(node -> TraceNodeItem.of(node, includePayload)).toList();
        return new TraceRunDetail(TraceRunItem.of(run), nodes);
    }

    public record TraceRunItem(Long id, String bizType, Long bizId, String status,
                               Long totalCostMs, String errorMsg, LocalDateTime createdAt) {
        public static TraceRunItem of(TraceRun run) {
            return new TraceRunItem(run.getId(), run.getBizType(), run.getBizId(), run.getStatus(),
                    run.getTotalCostMs(), run.getErrorMsg(), run.getCreatedAt());
        }
    }

    public record TraceNodeItem(String name, Integer seq, Long costMs, String status,
                                String error, String input, String output) {
        static TraceNodeItem of(TraceNode node, boolean includePayload) {
            return new TraceNodeItem(node.getName(), node.getSeq(), node.getCostMs(), node.getStatus(),
                    node.getError(), includePayload ? preview(node.getInput()) : null,
                    includePayload ? preview(node.getOutput()) : null);
        }
    }

    public record TraceRunDetail(TraceRunItem run, List<TraceNodeItem> nodes) {
    }

    public record TraceRunPage(List<TraceRunItem> items, long total, int page, int size) {
    }

    private static String preview(String text) {
        if (text == null || text.length() <= NODE_TEXT_PREVIEW) {
            return text;
        }
        return text.substring(0, NODE_TEXT_PREVIEW) + TRUNCATED_SUFFIX;
    }
}
