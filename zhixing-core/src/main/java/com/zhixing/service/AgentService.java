package com.zhixing.service;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.common.BusinessException;
import com.zhixing.common.ErrorCode;
import com.zhixing.common.auth.AuthContext;
import com.zhixing.common.auth.CurrentUser;
import com.zhixing.config.AgentProperties;
import com.zhixing.core.agent.AgentCancellation;
import com.zhixing.core.agent.AgentRunContext;
import com.zhixing.core.agent.ConfirmManager;
import com.zhixing.core.agent.PendingToolCall;
import com.zhixing.core.agent.ReActEngine;
import com.zhixing.core.agent.Tool;
import com.zhixing.core.agent.ToolExecutor;
import com.zhixing.core.agent.ToolRegistry;
import com.zhixing.core.ownership.OwnedRun;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.UserContextQueries;
import com.zhixing.core.ownership.UserTurnContexts;
import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.mapper.AgentRunMapper;
import com.zhixing.dao.mapper.QaMessageMapper;
import com.zhixing.infra.llm.dto.ToolCall;
import com.zhixing.infra.sse.SseEmitterSink;
import com.zhixing.infra.sse.SseEventSink;
import com.zhixing.infra.trace.TraceContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Agent SSE 编排（详设 13-阶段3 §10，与 QaService 同构）：run/confirm/cancel 三入口。
 *
 * <p>run：建/复用会话 → user 消息落 qa_message(engine='agent') → agent_run(RUNNING) 落库
 * → agent-pool 异步交 {@link ReActEngine}；confirm：从 agent_run 快照重建 messages →
 * approve 执行 pending（工具实现自校验对象存在性，失败以错误结果回填自纠）/ reject 回填
 * 拒绝文案 → 状态回 RUNNING → 新 SSE 续跑（iterations 延续）；cancel：置位
 * {@link AgentCancellation}（活动表查不到时兜底标记 RUNNING 残留行）。
 *
 * <p>事件协议零改动：start/thinking/content/tool_call/tool_result/confirm_request/cancel/error/done
 * 均为既有协议事件类型的使用；终态成对规则与 QA 同构（engine 内部兜底全部异常）。
 */
@Slf4j
@Service
public class AgentService {

    private static final String ENGINE_AGENT = "agent";

    private final ReActEngine engine;

    private final ConfirmManager confirmManager;

    private final ToolRegistry toolRegistry;

    private final ToolExecutor toolExecutor;

    private final AgentRunMapper runMapper;

    private final QaMessageMapper messageMapper;

    private final AgentProperties props;

    private final Executor agentPool;

    /** 长期记忆门面（R-T4 §2.3）：system 尾部注入 + 回合收尾异步仲裁；异常自吞。 */
    private final com.zhixing.core.memory.LongTermMemoryService longTermMemory;

    /** Trace 埋点（v1.1）：AGENT 链路建 run（钉死与 agent_run 同 id）+ 回合终态回写。 */
    private final com.zhixing.infra.trace.TraceRecorder trace;

    /** 权限判定单点（02 §B2）：run 与 confirm 的 SSE 同权——检查在 service 入口。 */
    private final PermissionService permissionService;

    /** 审计（02 §B3）：确认批准/拒绝事件。 */
    private final AuditRecorder audit;

    private final UserTurnContexts turnContexts;

    private final UserContextQueries contextQueries;

    /** 活动运行的取消注册表（runId → cancellation）；进程重启后残留行由 cancel 接口兜底标记。 */
    private final Map<Long, AgentCancellation> active = new ConcurrentHashMap<>();

    public AgentService(ReActEngine engine, ConfirmManager confirmManager, ToolRegistry toolRegistry,
                        ToolExecutor toolExecutor, AgentRunMapper runMapper,
                        UserTurnContexts turnContexts, QaMessageMapper messageMapper,
                        AgentProperties props, @Qualifier("agent-pool") Executor agentPool,
                        com.zhixing.core.memory.LongTermMemoryService longTermMemory,
                        com.zhixing.infra.trace.TraceRecorder trace,
                        PermissionService permissionService, AuditRecorder audit,
                        UserContextQueries contextQueries) {
        this.engine = engine;
        this.confirmManager = confirmManager;
        this.toolRegistry = toolRegistry;
        this.toolExecutor = toolExecutor;
        this.runMapper = runMapper;
        this.turnContexts = turnContexts;
        this.messageMapper = messageMapper;
        this.props = props;
        this.agentPool = agentPool;
        this.longTermMemory = longTermMemory;
        this.trace = trace;
        this.permissionService = permissionService;
        this.audit = audit;
        this.contextQueries = contextQueries;
    }

    // ===== 入口一：发起新运行 =====

    public SseEmitter run(AgentRunRequest req) {
        // 权限在 service 入口（02 §B2 调用点清单）：kbId 可空（无库任务如查时间），
        // 非空必须过库权限；异常在 HTTP 层翻译为 A0006，不产生 SSE
        if (req.getKbId() != null) {
            permissionService.requireAccess(req.getKbId());
        }
        CurrentUser user = AuthContext.current();
        OwnedSession session = req.getSessionId() == null
                ? turnContexts.createSession(req.getInput().substring(0, Math.min(20, req.getInput().length())))
                : turnContexts.requireForAppend(req.getSessionId());
        long userMsgId = saveUserMessage(session.id(), req.getInput());
        OwnedRun agentRun = turnContexts.createRun(session, req.getKbId(), req.getInput());
        long runId = agentRun.id();
        // trace run 与 agent_run 同 id 建立（节点埋点以 agent runId 为键，缺行即孤儿——v1.1 修复）
        trace.startRun("AGENT", session.id(), runId);
        // 一个 run 一个 TraceContext（v1.1 修复④）：贯穿首跑 / confirm 挂起 / 续跑全部段，
        // 节点 seq 全 run 严格递增（计数器从库内已落 max(seq) 续起，重启后 confirm 依然正确）
        TraceContext traceCtx = trace.openContext(runId);

        List<com.zhixing.infra.llm.dto.ChatMessage> messages = new java.util.ArrayList<>();
        // 长期记忆注入（R-T4 §2.3，DL-17 ②）：system 后追加独立 user 提示块（评审 P7：
        // 曾拼进 system 尾部，供应商对角色的区分失效；与 QA 侧 buildMultiTurnMessages 同序同源）
        messages.add(com.zhixing.infra.llm.dto.ChatMessage.system(SYSTEM_PROMPT));
        String memoryBlock = longTermMemory.injectionBlock(session);
        if (memoryBlock != null) {
            messages.add(com.zhixing.infra.llm.dto.ChatMessage.user(memoryBlock));
        }
        // 会话历史回放（v1.1）：此前 Agent 跨 run 完全失忆——「执行删除」这类续指令在新 run 里
        // 无从理解（2026-10-26 用户实测暴露）。回放近 8 轮（16 条，与 QA 窗口口径一致），仅取
        // user/assistant 文本；工具明细留在 agent_run_step/trace，不进上下文。当前输入在发起新
        // run 前已入库，排除之避免重复。
        List<QaMessage> history = new java.util.ArrayList<>(messageMapper.selectList(new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getSessionId, session.id())
                .ne(QaMessage::getId, userMsgId)
                .orderByDesc(QaMessage::getId)
                .last("LIMIT 16")));
        java.util.Collections.reverse(history);
        for (QaMessage m : history) {
            if ("user".equals(m.getRole())) {
                messages.add(com.zhixing.infra.llm.dto.ChatMessage.user(m.getContent()));
            } else if ("assistant".equals(m.getRole())) {
                messages.add(com.zhixing.infra.llm.dto.ChatMessage.assistant(m.getContent()));
            }
        }
        messages.add(com.zhixing.infra.llm.dto.ChatMessage.user(req.getInput()));
        return launch(agentRun, messages, 0, userMsgId, "start", req.getInput(), traceCtx, user);
    }

    // ===== 入口二：确认挂起恢复 =====

    public SseEmitter confirm(long runId, boolean approved) {
        // 先证明 Run 与所属会话都归当前用户，非属主不会读取快照、触达 CAS、工具、审计或 SSE。
        OwnedRun suspended = turnContexts.requireForControl(runId);
        if (suspended.kbId() != null) {
            permissionService.requireAccess(suspended.kbId());
        }
        if (!"WAITING_CONFIRM".equals(suspended.status())) {
            throw new BusinessException(ErrorCode.CLIENT_ERROR,
                    "当前状态不允许确认操作：" + suspended.status());
        }
        // owner-scoped CAS：并发第二个 confirm 或挂起期间归属变化都只能得到 0 行。
        if (runMapper.resumeFromConfirm(runId, suspended.ownerUserId()) == 0) {
            throw new BusinessException(ErrorCode.CLIENT_ERROR, "该确认已被处理，请勿重复提交");
        }
        List<com.zhixing.infra.llm.dto.ChatMessage> messages =
                confirmManager.deserializeMessages(suspended.messagesSnapshot());
        PendingToolCall pending = confirmManager.deserializePendingTool(suspended.pendingTool());
        int iterations = suspended.iterations();
        TraceContext traceCtx = trace.openContext(runId);

        String resultContent;
        if (!approved) {
            resultContent = "用户拒绝了该操作，请调整方案或向用户说明。";
        } else {
            Tool tool = toolRegistry.find(pending.name());
            if (tool == null) {
                resultContent = "工具已不可用：" + pending.name() + "。请向用户说明情况。";
            } else {
                ToolCall call = new ToolCall(pending.toolCallId(), pending.name(), pending.arguments());
                try {
                    resultContent = toolExecutor.execute(tool, call, runId, traceCtx, iterations).content();
                } catch (Exception e) {
                    resultContent = "工具执行异常：" + e.getMessage() + "。请向用户说明情况。";
                }
            }
        }
        messages.add(com.zhixing.infra.llm.dto.ChatMessage.toolResult(pending.toolCallId(), resultContent));

        CurrentUser actor = AuthContext.currentOrNull();
        audit.record(actor == null ? null : actor.id(), actor == null ? null : actor.username(),
                (approved ? AuditAction.AGENT_CONFIRM_APPROVE : AuditAction.AGENT_CONFIRM_REJECT).name(),
                "AGENT_RUN", String.valueOf(runId), AuditResult.OK,
                toolJson(pending.name()));

        return launch(suspended, messages, iterations, null, "start", suspended.input(), traceCtx, actor);
    }

    // ===== 入口三：取消 =====

    public void cancel(long runId) {
        OwnedRun run = turnContexts.requireForControl(runId);
        AgentCancellation cancellation = active.get(runId);
        if (cancellation != null) {
            cancellation.cancel();
            return;
        }
        if (!"RUNNING".equals(run.status())) {
            throw new BusinessException(ErrorCode.CLIENT_ERROR, "当前状态不可取消：" + run.status());
        }
        runMapper.cancelRunning(runId, run.ownerUserId());
    }

    public List<AgentRun> listRuns(Long sessionId) {
        return contextQueries.runs(sessionId);
    }

    // ===== 公共：起流（run 与 confirm 共用）=====

    /**
     * 起流（run 与 confirm 共用）。traceCtx 即 openContext 打开的 run 级上下文，随
     * AgentRunContext 交引擎贯穿全程。
     *
     * <p>身份传播（02 §B2 线内决策）：AuthContext 是请求级 ThreadLocal，而引擎跑在
     * agent-pool 异步段——这里在 HTTP 线程捕获 {@code user}，异步 lambda 内 set/finally
     * clear。工具线程由此携带发起人身份：写工具经 KbService 的 service 入口权限检查
     * （如 delete_document 删他人库文档会被 403，以 fail 结果回填模型自纠），审计也
     * 能记到真实 actor。不改动 ReAct 引擎与 Tool 签名（红线：只在 service 入口加权限）。
     *
     * <p>totalCostMs 口径（P8 注记，不改行为）：trace_run.total_cost_ms 与 agent_run.cost_ms
     * 均记「本次 launch 段」耗时——新 run 即全程；confirm 续跑段只计续跑段耗时，不含挂起前
     * 首段与挂起等待时长（挂起点与恢复点分属两次 HTTP，跨段总耗时无单一时钟可依）。
     */
    private SseEmitter launch(OwnedRun run,
                              List<com.zhixing.infra.llm.dto.ChatMessage> messages,
                              int startIteration, Long messageIdForStart, String startEvent,
                              String userInputForMemory, TraceContext traceCtx, CurrentUser user) {
        long runId = run.id();
        long sessionId = run.session().id();
        SseEmitter emitter = new SseEmitter(props.getEmitterTimeoutMs());
        SseEventSink sink = new SseEmitterSink(emitter);
        AgentCancellation cancellation = new AgentCancellation();
        active.put(runId, cancellation);
        // 断连/超时 → 取消链路（SseEmitterSink 内部回调只停外发，这里补业务取消）
        emitter.onTimeout(cancellation::cancel);
        emitter.onError(t -> cancellation.cancel());

        AgentRunContext ctx = new AgentRunContext(runId, sessionId, run.kbId(), messages, startIteration, traceCtx);
        CompletableFuture.runAsync(() -> {
            try {
                if (user != null) {
                    AuthContext.set(user);
                }
                long startMs = System.currentTimeMillis();
                try {
                    sink.send(startEvent, new EvStart(runId, messageIdForStart, ENGINE_AGENT));
                    engine.run(ctx, cancellation, sink);
                    // trace 终态回写：状态取 agent_run 实际落库值（COMPLETED/FAILED/SUSPENDED/CANCELLED 原样呈现）
                    AgentRun done = runMapper.selectById(runId);
                    trace.finishRun(runId, done == null ? "COMPLETED" : done.getStatus(),
                            System.currentTimeMillis() - startMs, done == null ? null : done.getErrorMsg());
                    // 回合收尾后：长期记忆异步仲裁（R-T4 §2.2；取最后一条 assistant 作为本轮回答，
                    // 挂起/取消等无回答场景由 blank 守卫跳过；response 不等待，异常自吞）
                    longTermMemory.arbitrateQuietlyAsync(run.session(), userInputForMemory,
                            lastAssistantContent(messages));
                } catch (Exception e) {
                    // engine 内部已兜底所有 Exception；到这里只剩 Error 级意外，补一次终态
                    trace.finishRun(runId, "FAILED", System.currentTimeMillis() - startMs, e.getMessage());
                    log.error("Agent 链路意外崩溃 runId={}", runId, e);
                    sink.trySend("error", new EvError("B0001", "服务内部错误"));
                    sink.trySend("done", new EvDone(null, null, null, null));
                    sink.complete();
                } finally {
                    active.remove(runId);
                }
            } finally {
                AuthContext.clear();
            }
        }, agentPool);
        return emitter;
    }

    /** 审计 detail 的安全 JSON（工具名等模型可控字符串不过手拼，序列化失败降级 null）。 */
    private String toolJson(String toolName) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(java.util.Map.of("tool", toolName == null ? "" : toolName));
        } catch (Exception e) {
            return null;
        }
    }

    /** messages 中最后一条 assistant 消息的 content（无则 null）。 */
    private static String lastAssistantContent(List<com.zhixing.infra.llm.dto.ChatMessage> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            com.zhixing.infra.llm.dto.ChatMessage m = messages.get(i);
            if ("assistant".equals(m.role())) {
                return m.content();
            }
        }
        return null;
    }

    // ===== 会话与消息（与 QA 共享会话；归属由 UserTurnContexts 保证）=====

    private long saveUserMessage(long sessionId, String input) {
        QaMessage message = new QaMessage();
        message.setId(IdUtil.getSnowflakeNextId());
        message.setSessionId(sessionId);
        message.setRole("user");
        message.setContent(input);
        message.setEngine(ENGINE_AGENT);
        message.setCreatedAt(LocalDateTime.now());
        messageMapper.insert(message);
        return message.getId();
    }

    /** ToolResult → SSE 事件的窄化视图已并入 confirm 主流程。 */

    // ===== 请求/事件载体 =====

    record EvStart(long runId, Long messageId, String engine) {
    }

    record EvError(String code, String message) {
    }

    record EvDone(Long messageId, Integer promptTokens, Integer completionTokens, Long costMs) {
    }

    private static final String SYSTEM_PROMPT = loadSystemPrompt();

    private static String loadSystemPrompt() {
        try {
            return new String(new org.springframework.core.io.ClassPathResource("prompts/agent-system-v1.md")
                    .getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("prompts/agent-system-v1.md 缺失", e);
        }
    }
}
