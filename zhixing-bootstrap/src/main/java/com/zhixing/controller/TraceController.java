package com.zhixing.controller;

import com.zhixing.common.Result;
import com.zhixing.service.TraceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Trace 观测查询（概设 §6）：run 倒序分页列表 + run 详情（nodes 按 seq 全量）。
 * 只读；controller 层零权限判断（02 §B2，D14）——列表与详情的归属收敛统一在
 * TraceService 入口判定（F-06，T9-1：本人会话的 run 或系统 ADMIN）。
 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {

    private static final int MAX_PAGE_SIZE = 100;

    private final TraceService traceService;

    public TraceController(TraceService traceService) {
        this.traceService = traceService;
    }

    @GetMapping("/runs")
    public Result<TraceService.TraceRunPage> listRuns(@RequestParam(required = false) String bizType,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(Math.max(1, size), MAX_PAGE_SIZE);
        return Result.ok(traceService.listRuns(bizType, safePage, safeSize));
    }

    @GetMapping("/runs/{id}")
    public Result<TraceService.TraceRunDetail> getRun(@PathVariable Long id) {
        return Result.ok(traceService.getRunDetail(id));
    }
}
