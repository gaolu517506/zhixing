package com.zhixing.controller;

import com.zhixing.common.Result;
import com.zhixing.service.TraceService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 用户本人 Trace 查询；ADMIN 全量运维查询由 AdminOperationsController 独立承担。 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {

    private final TraceService traceService;

    public TraceController(TraceService traceService) {
        this.traceService = traceService;
    }

    @GetMapping("/runs")
    public Result<TraceService.TraceRunPage> listRuns(@RequestParam(required = false) String bizType,
                                                      @RequestParam(defaultValue = "1") int page,
                                                      @RequestParam(defaultValue = "20") int size) {
        return Result.ok(traceService.listRuns(bizType, page, size));
    }

    @GetMapping("/runs/{id}")
    public Result<TraceService.TraceRunDetail> getRun(@PathVariable Long id) {
        return Result.ok(traceService.getRunDetail(id));
    }
}
