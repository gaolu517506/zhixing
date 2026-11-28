package com.zhixing.controller;

import com.zhixing.common.Result;
import com.zhixing.core.ownership.OperationsContextQueries;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.service.TraceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/** 独立 ADMIN 运维只读；不提供任何写操作、记忆查询或运行快照。 */
@RestController
@RequestMapping("/api/admin")
public class AdminOperationsController {

    private final OperationsContextQueries operationsQueries;
    private final TraceService traceService;

    public AdminOperationsController(OperationsContextQueries operationsQueries, TraceService traceService) {
        this.operationsQueries = operationsQueries;
        this.traceService = traceService;
    }

    @GetMapping("/conversations")
    public Result<List<QaSession>> conversations(@RequestParam(defaultValue = "50") int size) {
        return Result.ok(operationsQueries.sessions(size));
    }

    @GetMapping("/conversations/{id}/messages")
    public Result<List<QaMessage>> messages(@PathVariable long id) {
        return Result.ok(operationsQueries.messages(id));
    }

    @GetMapping("/agent-runs")
    public Result<List<OperationsRunItem>> runs(@RequestParam(required = false) Long sessionId,
                                                @RequestParam(defaultValue = "50") int size) {
        return Result.ok(operationsQueries.runs(sessionId, size).stream().map(OperationsRunItem::of).toList());
    }

    @GetMapping("/agent-runs/{id}")
    public Result<OperationsRunItem> run(@PathVariable long id) {
        return Result.ok(OperationsRunItem.of(operationsQueries.run(id)));
    }

    @GetMapping("/trace/runs")
    public Result<TraceService.TraceRunPage> traceRuns(@RequestParam(required = false) String bizType,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return Result.ok(traceService.listOperationsRuns(bizType, page, size));
    }

    @GetMapping("/trace/runs/{id}")
    public Result<TraceService.TraceRunDetail> traceRun(@PathVariable long id) {
        return Result.ok(traceService.getOperationsRunDetail(id));
    }

    /** 白名单 Run 视图：明确排除 messagesSnapshot/pendingTool。 */
    public record OperationsRunItem(Long id, Long sessionId, Long userId, Long kbId, String input, String status,
                                    Integer iterations, String errorMsg, Integer promptTokens,
                                    Integer completionTokens, Long costMs, LocalDateTime createdAt) {
        static OperationsRunItem of(AgentRun run) {
            return new OperationsRunItem(run.getId(), run.getSessionId(), run.getUserId(), run.getKbId(),
                    run.getInput(), run.getStatus(), run.getIterations(), run.getErrorMsg(),
                    run.getPromptTokens(), run.getCompletionTokens(), run.getCostMs(), run.getCreatedAt());
        }
    }
}
