package com.zhixing.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.common.BusinessException;
import com.zhixing.common.ErrorCode;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.common.auth.CurrentUser;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceNode;
import com.zhixing.dao.entity.TraceRun;
import com.zhixing.dao.mapper.QaSessionMapper;
import com.zhixing.dao.mapper.TraceNodeMapper;
import com.zhixing.dao.mapper.TraceRunMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Trace 观测查询（02-技术方案 §B2 调用点清单）：run 详情与列表均按归属收敛——
 * 本人（qa_session.user_id 归属）或系统 ADMIN 可见，非归属人统一 A0006（不泄露他人
 * run 的存在性）。F-06（T9-1）：列表镜像详情的属主判定口径（bizId → qa_session.user_id），
 * 非 ADMIN 仅见自己会话的 run。
 */
@Service
public class TraceService {

    private final TraceRunMapper runMapper;

    private final TraceNodeMapper nodeMapper;

    private final QaSessionMapper sessionMapper;

    public TraceService(TraceRunMapper runMapper, TraceNodeMapper nodeMapper,
                        QaSessionMapper sessionMapper) {
        this.runMapper = runMapper;
        this.nodeMapper = nodeMapper;
        this.sessionMapper = sessionMapper;
    }

    public TraceRunDetail getRunDetail(long id) {
        TraceRun run = runMapper.selectById(id);
        if (run == null) {
            throw new BusinessException(ErrorCode.CLIENT_ERROR, "Trace run 不存在：" + id);
        }
        CurrentUser user = AuthContext.current();
        if (!user.isAdmin()) {
            QaSession session = run.getBizId() == null ? null : sessionMapper.selectById(run.getBizId());
            if (session == null || session.getUserId() == null || !user.id().equals(session.getUserId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "仅运行归属人可查看该 Trace");
            }
        }
        List<TraceNodeItem> nodes = nodeMapper.selectList(new LambdaQueryWrapper<TraceNode>()
                        .eq(TraceNode::getRunId, id)
                        .orderByAsc(TraceNode::getSeq))
                .stream().map(TraceNodeItem::of).toList();
        return new TraceRunDetail(TraceRunItem.of(run), nodes);
    }

    /**
     * F-06（T9-1）列表属主收敛：镜像 {@link #getRunDetail} 的判定口径——非 ADMIN 的
     * 可见集 = bizId 指向本人 qa_session 的 run（INGEST 等非会话 run 与详情一致地对
     * 非 ADMIN 不可见）；系统 ADMIN 全量。过滤下沉 SQL（bizId IN 本人会话集），
     * 分页与 total 同口径，不出现「总数对不上条目」的泄漏面。
     */
    public TraceRunPage listRuns(String bizType, int page, int size) {
        CurrentUser user = AuthContext.current();
        List<Long> ownedSessionIds = List.of();
        if (!user.isAdmin()) {
            ownedSessionIds = sessionMapper.selectList(new LambdaQueryWrapper<QaSession>()
                            .select(QaSession::getId)
                            .eq(QaSession::getUserId, user.id()))
                    .stream().map(QaSession::getId).toList();
            if (ownedSessionIds.isEmpty()) {
                return new TraceRunPage(List.of(), 0, page, size);
            }
        }
        long total = runMapper.selectCount(baseWrapper(bizType, ownedSessionIds, user));
        List<TraceRunItem> items = runMapper.selectList(baseWrapper(bizType, ownedSessionIds, user)
                        .orderByDesc(TraceRun::getId)
                        .last("LIMIT " + size + " OFFSET " + (long) (page - 1) * size))
                .stream().map(TraceRunItem::of).toList();
        return new TraceRunPage(items, total, page, size);
    }

    /** 列表查询基础条件（bizType 过滤 + 属主过滤；每次新建 wrapper，避免 LIMIT 串入 count）。 */
    private LambdaQueryWrapper<TraceRun> baseWrapper(String bizType, List<Long> ownedSessionIds, CurrentUser user) {
        return new LambdaQueryWrapper<TraceRun>()
                .eq(bizType != null && !bizType.isBlank(), TraceRun::getBizType, bizType)
                .in(!user.isAdmin(), TraceRun::getBizId, ownedSessionIds);
    }

    // ===== 视图（自 TraceController 下沉，协议不变） =====

    /** 详情页 input/output 展示截断长度（落库上限 2000，前端只需预览）。 */
    private static final int NODE_TEXT_PREVIEW = 200;

    private static final String TRUNCATED_SUFFIX = "…(truncated)";

    public record TraceRunItem(Long id, String bizType, Long bizId, String status,
                               Long totalCostMs, String errorMsg, LocalDateTime createdAt) {

        public static TraceRunItem of(TraceRun run) {
            return new TraceRunItem(run.getId(), run.getBizType(), run.getBizId(), run.getStatus(),
                    run.getTotalCostMs(), run.getErrorMsg(), run.getCreatedAt());
        }
    }

    public record TraceNodeItem(String name, Integer seq, Long costMs, String status,
                                String error, String input, String output) {

        static TraceNodeItem of(TraceNode node) {
            return new TraceNodeItem(node.getName(), node.getSeq(), node.getCostMs(), node.getStatus(),
                    node.getError(), preview(node.getInput()), preview(node.getOutput()));
        }
    }

    public record TraceRunDetail(TraceRunItem run, List<TraceNodeItem> nodes) {
    }

    /** run 列表分页（自 TraceController 下沉，JSON 协议不变）。 */
    public record TraceRunPage(List<TraceRunItem> items, long total, int page, int size) {
    }

    private static String preview(String text) {
        if (text == null || text.length() <= NODE_TEXT_PREVIEW) {
            return text;
        }
        return text.substring(0, NODE_TEXT_PREVIEW) + TRUNCATED_SUFFIX;
    }
}
