# 知行（Zhixing）架构理解文档

> 面向第一次接触本仓库的读者。本文以当前 `main`（`04d157b`，v2.2 归属与隔离代码已合入）的**实际代码**为准，逐层建立心智模型；`README.md` 与部分 `package-info.java` 有少量历史漂移，见文末「文档漂移提示」。
>
> 一句话：**知 = 检索增强问答（RAG），行 = 工具执行（Agent）**。知行是一个单体 Spring Boot 后端 + React 控制台的企业私有知识库平台，重点不在「接一个大模型」，而在**把多轮流式问答、可恢复的 Agent 执行、用户私有长期记忆、认证/组织隔离与可观测性做成一条可验证的工程链路**。

---

## 1. 项目定位与统一语言

### 1.1 它解决什么问题

- 文档入库：上传 PDF / Word / PPT / HTML / TXT / Markdown，经 Tika 解析、固定长度分块、Embedding 向量化写入 PostgreSQL。
- 混合检索问答：向量召回 + 关键词召回并行，RRF 融合后交给 LLM 流式作答，答案带引用来源（SSE）。
- Agent 执行：自研 ReAct 循环，多轮调用本地工具或 MCP 远程工具；写操作（如删文档）挂起等待人工确认，确认可跨请求、跨进程重启恢复。
- 跨会话长期记忆：回合结束后异步仲裁出用户偏好，按用户隔离存储，在 QA 与 Agent 两条链路注入。
- 多用户生产化：登录会话、开放 API Token、知识库 ACL、组织隔离、审计、意图路由、评测向导、管理后台。

### 1.2 `CONTEXT.md` 的五个领域词（v2.2 / ADR-0001 的核心）

v2.2 的 ADR-0001（提交 `9405790`，领域词汇沉淀在根目录 `CONTEXT.md`）把「谁能看什么」从零散权限判断收敛为统一语言：

| 术语 | 含义 | 代码落点 |
|:--|:--|:--|
| **对话归属（Conversation Ownership）** | 会话、消息、Agent 运行归发起用户所有；共享知识库访问权不等于共享对话 | `core/ownership/`：`OwnedSession` / `OwnedRun` capability、`UserTurnContexts` / `UserContextQueries`、`MyBatisUserTurnContexts` |
| **运维只读（Operations Read-only）** | 系统 ADMIN 可通过独立管理查询读取会话/运行/Trace 排障，但不能续写对话、确认或取消运行；用户入口对 ADMIN 也只返回其本人资源 | `OperationsContextQueries` / `MyBatisOperationsContextQueries`、`AdminOperationsController`、`TraceService` 双入口 |
| **长期记忆（Long-term Memory）** | 属单一用户、QA 与 Agent 共享的跨会话偏好；组织成员与系统管理员默认不可读；工具结果与运行快照不是长期记忆 | `core/memory/LongTermMemoryService`、`MemoryWriter`、`agent_memory.user_id`、`MemoryProperties.longTerm.enabled`（默认 `false`） |
| **隔离记忆（Quarantined Memory）** | 无法唯一确认属主的历史记忆，状态置 `QUARANTINED`，不参与任何用户注入 | `V8__user_ownership_expand.sql`、`AgentMemoryMapper.selectActiveByUser`（只查本人 `ACTIVE`） |
| **未归属记录（Unattributed Record）** | 无法唯一确认属主或归属冲突的历史会话 / Run / Trace，普通用户不可访问，仅 ADMIN 运维只读可核查 | `V8` 保持 `user_id IS NULL`；`QaSessionMapper` / `AgentRunMapper` / `TraceRunMapper` 的 owned 查询 fail-closed；`OperationsContextQueries` 可查 |

> ADR-0001 的完整文本没有作为独立文件入库（仓库约定 `/docs/` 原本不入库），但提交信息与 `CONTEXT.md` 完整表达了决策；代码中的 `ArchitectureGuardTest` 用反射锁住了几条不变量（capability 构造器包私有、`TraceController` 不直接注入 Mapper、confirm CAS 必须带属主条件等）。

---

## 2. Maven 多模块分层与依赖方向

### 2.1 模块图（以各 `pom.xml` 为准）

```mermaid
flowchart TD
    bootstrap[zhixing-bootstrap<br/>Application / controller / AuthFilter / resources / db]
    core[zhixing-core<br/>core 引擎 / infra 适配 / dao / service 编排]
    llm[zhixing-llm<br/>自研 OpenAI 兼容模型客户端]
    framework[zhixing-framework<br/>common 协议 / config 配置 / infra-sse]
    frontend[frontend<br/>React 18 + TS + Vite 控制台]
    mcp[mcp-server-demo<br/>Node MCP 演示 server]

    bootstrap --> core
    core --> framework
    core --> llm
    llm --> framework
    frontend -. HTTP/SSE .-> bootstrap
    bootstrap -. stdio 子进程 .-> mcp
```

根 `pom.xml` 的 reactor 顺序是 `framework → llm → core → bootstrap`。准确依赖关系是：

- `zhixing-framework`：无内部模块依赖。`common/` 是统一协议与异常、认证上下文；`config/` 是 `@ConfigurationProperties` 与线程池/Jackson/OkHttp/CORS 装配；`infra/sse/` 是 SSE 出口抽象。
- `zhixing-llm`：只依赖 `framework`。提供 `ChatClient` / `EmbeddingClient` / `RerankClient` 接口与实现、纯函数 SSE 解析、容错装饰器。
- `zhixing-core`：同时依赖 `framework` 和 `llm`。内部四块：
  - `core/`：领域引擎与纯逻辑——`ingest`、`retrieval`、`memory`、`eval`、`agent`、**`ownership`（v2.2）**。
  - `infra/`：技术设施适配——`vector`（pgvector）、`keyword`（pg_trgm）、`storage`（Local/MinIO）、`trace`（手写埋点）、`mcp`（stdio 客户端）。
  - `dao/`：MyBatis-Plus 实体、Mapper 与注解 SQL、`JsonbTypeHandler`；全项目唯一允许手写 SQL 的层。
  - `service/`：用例编排与事务边界、权限单点、审计、认证、组织、评测、Agent 工具。
- `zhixing-bootstrap`：只直接依赖 `core`（传递获得 `llm` / `framework`）。包含启动类、controller、`AuthFilter`、`application.yaml`、`db/V1–V9`、`demo/` 示例文档。
- `frontend/`：独立 Vite 工程；开发期代理 `/api` 到 9090。
- `mcp-server-demo/`：可选 Node 演示 MCP server，默认不启用。

> 阅读提示：模块依赖是单向的，但 `core` 包内部并非严格「core → service」零反向——例如 `IngestionPipeline` 调 `KbService.replaceChunks` 写库、`LongTermMemoryService` 位于 `core/memory` 上标了 `@Service`。这些通过 `@Lazy` 或职责归类处理，读源码时以实际 `import` 为准。

### 2.2 关键设计约定

- **Controller 不写业务**：参数校验、`Result` / `SseEmitter` 协议翻译、异常翻译；权限判定统一在 `service` 入口（`PermissionService`），controller 零权限判断。
- **事务边界在 service**：如 `KbService` 的建库/删库/替换分块、`AdminUserService.patch`、`OrgService.putKbs` / `putMembers`。
- **统一响应**：`Result<T>`，成功 `code="0"`；错误码分段 A（客户端）/ B（服务端）/ C（远程模型）/ K（知识库）/ Q（问答）。HTTP 通常恒 200，但认证权限段例外：`A0005 → 401`、`A0006 → 403`、`A0007 → 429`（`GlobalExceptionHandler` 与 `AuthFilter` 对齐）。
- **ID 与 JSON**：Hutool 雪花 ID；`JacksonConfig` 把所有 `Long/long` 序列化成字符串，防 JS 精度丢失；前端 `lib/json.ts` 另做 `id/id字段` 保护。JSONB 列以 `String` 存于实体、用 `JsonbTypeHandler` 以 `Types.OTHER` 绑定。
- **线程池隔离**：`ingest-pool`、`qa-pool`、`retrieval-pool`、`agent-pool`、`eval-pool`、`memory-pool` 分开装配；`ReActEngine` 与 `ToolExecutor` 内部另有 `LLM_POOL` / `TOOL_POOL` 固定池。原因统一：链路任务会阻塞等待子任务，混池会嵌套提交饿死。`memory-pool` 用 `DiscardPolicy`（记忆是增强，宁可漏也不反压主链路），其余多为 `CallerRunsPolicy` 做背压。

---

## 3. 核心请求链路

### 3.1 文档入库 Ingest

```mermaid
sequenceDiagram
    participant C as KbController
    participant S as KbService
    participant FS as FileStorage
    participant DB as PostgreSQL
    participant P as IngestionPipeline
    participant T as Tika/Chunker
    participant E as EmbeddingClient

    C->>S: POST /api/kb/{kbId}/documents
    S->>S: requireKb + PermissionService.requireAccess
    S->>S: 扩展名校验 + SHA-256
    S->>DB: 同库同 hash 查重
    alt 命中幂等
        S-->>C: 返回已有文档（X-Idempotent-Hit: true）
    else 新文件
        S->>FS: store(docId, fileName, bytes)
        S->>DB: insert kb_document(status=UPLOADED)
        S->>P: submit(docId) 到 ingest-pool
        S-->>C: 返回 documentId/status
        P->>DB: 状态 PARSING
        P->>FS: read 相对路径 → 临时文件
        P->>T: Tika parse → text
        P->>DB: 状态 CHUNKING
        T->>T: FixedSizeChunker（KB 的 chunk_size/overlap）
        P->>DB: 状态 EMBEDDING
        P->>E: 按 batch-size 分批 embedAll（单批最多重试 3 次）
        P->>S: replaceChunks(docId, rows)（先删后插，单事务）
        P->>DB: 状态 COMPLETED + chunk_count
    end
```

关键文件：

- 入口/权限/幂等/存储：`zhixing-bootstrap/.../controller/KbController.java`、`zhixing-core/.../service/KbService.java`
- 管线与状态机：`zhixing-core/.../core/ingest/IngestionPipeline.java`、`DocumentStatus.java`
- 解析与分块：`core/ingest/TikaDocumentParser.java`、`FixedSizeChunker.java`（五条切分规则固化在单测）
- 存储双实现：`infra/storage/LocalFileStorage.java` / `MinioFileStorage.java`，由 `zhixing.storage.type=local|minio` 条件装配；接口 `FileStorage`
- 写库：`dao/mapper/KbChunkMapper.insertBatch` 用 `#{embedding}::vector` 绑定；`RetrievalQueryMapper` 负责检索 SQL

细节：`DocumentParser.SUPPORTED_EXTENSIONS = {pdf, docx, pptx, html, txt, md}`；分块参数取自知识库行（默认 500 字 / 50 重叠）；入库失败把 `status=FAILED` 并写安全化后的 `error_msg`（真实堆栈只进日志）；`upload` 判重先于落盘，并发上传的极端双写窗口在注释中已声明为单用户规模可接受。删文档/删库的磁盘删除失败只告警不回滚，因为磁盘不是事务资源。

### 3.2 多轮检索问答 QA（SSE）

```mermaid
sequenceDiagram
    participant FE as 前端 ChatPage/useRagTurn
    participant QC as QaController
    participant QS as QaService
    participant OWN as ownership seam
    participant MEM as SessionMemory/Summarizer/Rewriter
    participant R as RetrievalEngine
    participant DB as pgvector+pg_trgm
    participant LLM as ChatClient
    participant LTM as LongTermMemoryService

    FE->>QC: POST /api/qa/stream {kbId?, sessionId?, question}
    QC->>QS: streamQa(req)
    QS->>QS: kbId 非空 requireAccess；为空检查路由开关与 accessibleKbIds
    QS->>OWN: createSession 或 requireForAppend → OwnedSession
    QS->>DB: 保存 user 消息
    QS-->>FE: 返回 SseEmitter
    Note over QS: qa-pool 异步执行 runQa
    QS->>QS: trace.startRun(QA) + 可选 route 三级意图路由
    QS-->>FE: event start（含 routedKbIds/routedRouteName additive）
    QS->>MEM: load OwnedSession → 窗口历史；达 9 轮触发同步滚动摘要
    QS->>MEM: LlmQueryRewriter（有历史/摘要才调用；失败降级原问题）
    QS->>R: retrieve(kbId, standaloneQuestion, keywords, budget)
    par 双通道并行（retrieval-pool）
        R->>DB: vectorTopK：embedding + 1-(embedding<=>query) HNSW cosine
        R->>DB: keywordTopK：pg_trgm similarity/% 或多关键词 OR
    end
    R->>R: RrfFuser k=60 融合 → rerank（默认 Noop）→ top 5
    QS->>LTM: injectionBlock(OwnedSession)【已知用户偏好】
    QS->>LLM: stream（system + 记忆块 + 窗口历史 + 资料/问题）
    loop 流式增量
        LLM-->>QS: content/thinking
        QS-->>FE: event content / thinking
    end
    QS->>DB: 保存 assistant 消息（sources JSONB）
    QS-->>FE: event sources + event done（终态成对）
    QS->>LTM: arbitrateQuietlyAsync(OwnedSession, 本轮问答)（memory-pool 异步）
```

关键点：

- **同步入口 / 异步链路**：`streamQa` 在 HTTP 线程只做权限、会话能力签发、user 消息落库，然后把 `runQa` 提交 `qa-pool`。`AuthContext` 是请求级 `ThreadLocal`，所以需要权限的 `accessibleKbIds` 在同步段算好传入异步段（代码注释记录了真机走查抓获过的异步缺失问题）。
- **意图路由（F11，`zhixing.route.enabled=true` 默认）**：`kbId` 可空时 `QaService` 走 trace `route` 节点，`IntentRouter.route` 三级顺序：①关键词命中（按命中词数排序）→ ②LLM 分类（可选 `route.llm-enabled`）→ ③回落 `accessibleKbIds` 全集；任何规则目标都要与可见库求交集，交集空则视为未命中继续下一级。多目标时 QA 当前取第一个作为检索库，SSE `start` 携带全集，前端在气泡顶部展示「已路由到」。Agent 仍要求显式选库（前端限制；后端 `AgentService.run` 允许 `kbId` 为空）。
- **多轮记忆**：`SessionMemory.load(OwnedSession)` 取 `qa_session.summary_text` 与最近 `memory.window-size=8` 轮完整 user/assistant（尾部半轮不入窗）；`Summarizer` 在完成轮数达到 `summary.trigger-turns=9` 时同步滚动，只取窗口外最早 4 轮（最多 8 条消息），失败降级维持旧摘要；`LlmQueryRewriter` 首轮不调用，解析失败重试一次，最终失败降级原问题并返回空关键词；所有降级都不进入 failure 路径。
- **Prompt 组装**：`rewrite.enabled=true` 时用 `prompts/rag-system-v1.md` + 可选长期记忆 user 块 + 窗口历史 + 最后 user（资料块 + 空行 + 独立问题）；关闭时回到 `prompts/rag-v0.md` 单 prompt 形态。资料块格式 `[i] （来源：docName）\ncontent`，`SourceRef` 截取前 120 字。
- **终态成对与断连语义**：每条 SSE 流恰好一个终态语义 + `done`。QA 正常：`sources + done`；异常：已生成内容先落库，再 `error + done`；`finish()` 的异常兜底也必须走到 `done + complete()`。`SseEmitterSink` 在客户端断开后置 `clientGone`，服务端继续生成、继续落库，只是不再外发。
- **长期记忆注入**：`LongTermMemoryService.injectionBlock(OwnedSession)` 只查该用户 `ACTIVE`，默认限 20 条、总长 2000 字；QA 与 Agent 共享同一记忆池但按 `user_id` 隔离。

### 3.3 Agent ReAct 执行、写操作确认与挂起恢复

```mermaid
flowchart TD
    A[POST /api/agent/run] --> B[AgentService.run<br/>权限/会话归属/user 消息/createRun]
    B --> C[trace AGENT 与 agent_run 同 id<br/>SYSTEM + 长期记忆块 + 最近16条历史 + 输入]
    C --> D[launch: agent-pool + 传播 CurrentUser 到异步线程]
    D --> E[ReActEngine 循环]
    E --> F{取消检查 / ContextManager 水位治理<br/>max-iterations 耗尽注入强制收尾}
    F --> G[LLM 流式：thinking/content/tool_calls<br/>LLM_POOL 独立线程]
    G -->|无 tool_calls| H[assistant 答案落 qa_message<br/>agent_run=COMPLETED + done]
    G -->|有 tool_calls| I[assistant(toolCalls) 原样入列]
    I --> J{逐个 ToolCall}
    J -->|未知工具| K[错误结果回填模型自纠]
    J -->|读工具| L[ToolExecutor: TOOL_POOL 30s 超时<br/>trace tool 节点 + agent_run_step]
    J -->|requireConfirm 写工具| M[ConfirmManager.suspend<br/>messages_snapshot+pending_tool JSONB<br/>agent_run=WAITING_CONFIRM]
    M --> N[SSE confirm_request + done，当前流结束]
    L --> O[toolResult 按 toolCallId 配对回填<br/>连续同名失败>=3 注入提示]
    O --> E
    K --> O
    N --> P["POST /api/agent/runs/{id}/confirm"]
    P --> Q[OwnedRun requireForControl<br/>非属主/冲突/不存在→A0004]
    Q --> R[状态必须 WAITING_CONFIRM<br/>CAS resumeFromConfirm owner+session 一致]
    R --> S{approved?}
    S -->|是| T[执行 pending 工具<br/>ToolExecutor]
    S -->|否| U[回填拒绝文案]
    T --> V[audit AGENT_CONFIRM_APPROVE/REJECT<br/>补写 toolResult → launch 续跑]
    U --> V
    V --> E
```

关键文件与机制：

- 入口与编排：`controller/AgentController.java`、`service/AgentService.java`、`service/AgentRunRequest.java`
- 循环状态机：`core/agent/ReActEngine.java`（三条不变式见类注释：消息回填顺序、工具失败不终态/防死循环、取消与异常不吞已生成内容）
- 工具契约与执行：`core/agent/Tool.java`（`requireConfirm()` 显式声明写工具）、`ToolRegistry.java`、`ToolExecutor.java`、`ToolResult.java`
- 挂起恢复：`core/agent/ConfirmManager.java` 把全量 `messages` 和 `PendingToolCall(toolCallId,name,arguments)` 写入 `agent_run.messages_snapshot` / `pending_tool`，所以确认可以发生在原 SSE 结束任意久之后，甚至服务重启后（只要运行态状态和快照还在）。
- 上下文治理：`ContextManager.java` 超 `agent.max-context-chars=100000` 时先把最早的 `search_knowledge` 工具结果替换为截断标记，仍超限再调 LLM 摘要最早的**非 system、content 非空**消息；治理失败只告警不终态。
- 取消：`AgentCancellation` 协作取消 + `Future.cancel(true)` 打断当前 LLM 流；`AgentService.cancel` 先过 `OwnedRun requireForControl`，活动表有则 cancel，否则对 `RUNNING` 做 owner-scoped CAS 标记 `CANCELLED`（进程重启后的兜底）。
- **身份传播**：`launch` 在 HTTP 线程捕获 `CurrentUser`，在 `agent-pool` 异步 lambda 里 `AuthContext.set/finally clear`，这样工具调用内部走 `KbService` / `PermissionService` 时仍带真实发起人身份，审计也记真实 actor。
- **会话历史回放**：新 run 会读取同 session 最近 16 条 `qa_message`（8 轮，user/assistant 文本），排除当前输入，避免跨 run 失忆；工具明细走 `agent_run_step`/trace，不进对话上下文。
- **内置工具**（`service/agenttools/`）：
  - `get_current_time`（读）
  - `search_knowledge`（读，从可访问库中取第一库调用 `RetrievalEngine`）
  - `list_documents`（读，列出可访问库文档，可选 `kbName` 过滤）
  - `delete_document`（写，`requireConfirm=true`，执行时再过 `KbService.getDocument`/`deleteDocument` 权限）
- **MCP 扩展**：`infra/mcp/McpBootstrap` 仅在 `zhixing.agent.mcp.enabled=true` 时装配，`ApplicationReadyEvent` 启动 stdio 子进程，`McpClient` 包官方 SDK 做重连/退避，`McpToolAdapter` 把远程工具适配为 `Tool`（`requireConfirm=false`）；`ToolRegistry.registerAll` 对重名工具**本地优先**；启动失败只告警降级，Agent 无 MCP 工具照常工作。演示 server 在 `mcp-server-demo/server.mjs`（`echo`、`kb_stats`），使用前需 `npm install`。
- **SSE 事件**：Agent 复用统一终态协议：`start/thinking/content/tool_call/tool_result/confirm_request/cancel/error/done`；挂起时发 `confirm_request + done` 并结束本流，批准/拒绝后用同协议开一条续跑流，前端 `useAgentRun` 跨流累积时间线与回答。Agent 的 `trace_run.id` 钉死等于 `agent_run.id`，`trace.openContext(runId)` 从库内 `max(seq)` 续号，所以挂起前后同一 run 的节点 seq 连续。

### 3.4 长期记忆仲裁与隔离

```mermaid
flowchart LR
    T[回合结束<br/>QA finish 后 / Agent launch 结束] --> S[LongTermMemoryService.arbitrateQuietlyAsync<br/>同步捕获 OwnedSession.userId]
    S --> M[memory-pool 异步]
    M --> A[AgentMemoryMapper.selectActiveByUser<br/>只取本人 ACTIVE，limit max-inject]
    A --> AR[MemoryArbiter<br/>LLM → JSON 数组，坏 JSON 重试 1 次]
    AR --> OPS[ADD / SUPERSEDE / RETRACT<br/>sanitize 非法 action/越界 target]
    OPS --> W[MemoryWriter.apply ops, OwnedSession]
    W --> ADD[ADD: insert ACTIVE user_id=属主]
    W --> SUP[SUPERSEDE: 单条原子 CTE<br/>仅当 target 属本人且 ACTIVE，否则零副作用]
    W --> RET[RETRACT: UPDATE 仅本人 ACTIVE]
    Q[QUARANTINED / 历史冲突记录] -. 永不参与注入 .-> A
```

- 默认 `zhixing.memory.long-term.enabled=false`（Java 默认值与 yaml 双处都是 false）；部署完成 V8/V9 迁移与双用户验证后再显式开启。安全回滚也必须保持关闭，不能恢复全局 ACTIVE 查询。
- `MemoryArbiter` 的 prompt 在 `zhixing-core/src/main/resources/prompts/memory-arbiter-v1.md`，只允许稳定事实/偏好；`MemoryWriter.apply` 对单条操作失败只告警不抛出，跨属主 `SUPERSEDE/RETRACT` 在 SQL 条件层就零副作用（`MemoryWriterTest` / `MemoryOwnershipIntegrationTest` 锁定）。
- `V8` 两阶段迁移的回填规则是「宁缺毋滥」：会话只有在所有非空 Run 候选指向同一个真实用户时才回填；Run 只继承明确属主会话；记忆只经明确属主会话回填；其余无主/孤儿/冲突记忆统一 `QUARANTINED`，且重跑 V8 不会复活。`V9` 再加约束 `ACTIVE ⇒ user_id IS NOT NULL` 与状态枚举校验。
- `agent_memory.status` 取值：`ACTIVE / SUPERSEDED / RETRACTED / QUARANTINED`；`SUPERSEDED.superseded_by` 指向替代的新记忆。

### 3.5 认证、组织、对话归属与 ADMIN 运维只读

#### 认证与权限

```mermaid
flowchart LR
    REQ[HTTP 请求] --> F[AuthFilter]
    F -->|白名单 / OPTIONS / ERROR dispatch| PASS[放行]
    F -->|无 Bearer / 校验失败| E401[HTTP 401 + A0005]
    F --> W[AuthService.validate<br/>SHA-256 token_hash 查 auth_session<br/>未过期 + 用户 ACTIVE + 滑动续期]
    W -->|命中| CTX[AuthContext.set(CurrentUser, WEB)]
    W -->|未命中| R[ApiTokenService.resolve<br/>zxk_ 前缀 + SHA-256 + 原子扣减日配额]
    R -->|命中| CTX2[AuthContext.set(CurrentUser, API)]
    R -->|超额| E429[HTTP 429 + A0007]
    CTX --> CHAIN[Controller → Service（PermissionService 单点）]
    CTX2 --> CHAIN
    CHAIN --> CLEAR[finally AuthContext.clear]
```

- `AuthFilter`（bootstrap）白名单：`/api/health`、`/api/auth/login`、`/api/auth/setup*`、`/actuator/health`；`logout`/`me` 需要有效 Bearer。校验链自身异常返回 500，不伪装 401。
- `AuthService`：BCrypt 口令；登录签发 32 字节随机 base64url opaque token，库里只存 SHA-256；7 天有效期、剩余寿命不足 24h 才滑动续期（节流）；登录失败统一「账号或密码错误」防枚举，连续失败 5 次锁 5 分钟（单实例内存计数）；`/api/auth/setup` 仅 `auth_user` 空表时可用，创建首个 ADMIN 并直接签发会话，可选 `seed=true` 同步播种 `resources/demo/` 演示库（`DemoSeedService`）。
- 开放 API Token：`ApiTokenService` 实现 `TokenResolver`；`zxk_` + 32B 随机、库存 SHA-256；`consumeQuota` 单条 UPDATE 原子滚动日配额；`owner` 身份进入同一权限模型，`channel=API`。用户被禁用/删除则 token 不可用。
- 知识库权限单点 `PermissionServiceImpl`（规则以代码为准）：
  - `requireAccess(kbId)`：`visibility=ALL` ∪ 系统 ADMIN ∪ `kb_member` 直属成员 ∪ **库归属组织的成员**（`kb.org_id` 非空且当前用户在 `org_member`）。组织归属只扩大可见性，不授写权限。
  - `requireKbAdmin(kbId)`：系统 ADMIN ∪ `kb_member.role=ADMIN`。
  - `accessibleKbIds()`：SQL 取 `visibility='ALL'` ∪ `kb_member` ∪ `org_member` 对应组织库。`QaService`、`KbService.listKb`、Agent 的 `list_documents`/`search_knowledge` 都经此收敛。
- 组织管理 `OrgService`（`/api/admin/orgs`）：`POST/DELETE` 组织仅系统 ADMIN；组织列表仅系统 ADMIN；`members/kbs` 读写允许系统 ADMIN 或本组织 `org_member.role=ADMIN`；成员与库归属用 PUT 全量替换 → 差量计算 → 一条 `ORG_CHANGE` 审计。v2.2 修复了库归属越权：跨组织移动仅系统 ADMIN；组织管理员认领无归属库必须同时是该库管理员；`assignUnowned` / `moveToOrg` / `unassignFromOrg` 全部 CAS，0 行报「归属已变化」。
- 其他管理能力：`AdminUserService`（用户创建/禁用/启用/重置密码；禁用或重置密码在同一事务内撤销该用户全部 `auth_session` 与 `ACTIVE api_token`，启用不复活历史凭据）、`AdminKbAdminService`（全库列表/成员/visibility，`PERMISSION_CHANGE` 审计）、`ApiTokenService`（发放/吊销/列表，明文只返回一次）、`IntentRouteService`（系统 ADMIN 路由规则 CRUD 与干跑试测）、`AdminHealthService`（DB/存储/熔断态/计数聚合）、`AuditQueryService`（条件分页 + keyset CSV 导出，带 CSV 公式注入防护）、`EvalRunService`（发起需库管理员，详见 §5.4）。
- 审计：`AuditRecorderImpl` 仅 insert、失败只 warn；`AuditAction` 是闭合枚举（LOGIN/LOGOUT/KB_CREATE/KB_DELETE/DOC_UPLOAD/DOC_DELETE/AGENT_CONFIRM_APPROVE/AGENT_CONFIRM_REJECT/PERMISSION_CHANGE/TOKEN_ISSUE/TOKEN_REVOKE/USER_DISABLE/USER_ENABLE/EVAL_RUN/RESET_PASSWORD/ORG_CHANGE），由业务显式调用而非 AOP。

#### 会话/运行/Trace 归属 seam（v2.2）

```mermaid
flowchart TD
    U[普通用户入口<br/>/api/sessions /api/qa /api/agent /api/trace] --> T1[UserTurnContexts 写 / UserContextQueries 读]
    T1 --> T2[OwnedSession / OwnedRun<br/>包私有构造，只能由 ownership 包签发]
    T2 --> DB[(qa_session / qa_message / agent_run / trace_run)]
    ADMIN[系统 ADMIN 用户入口] -->|同样只返回本人资源| T1
    OPS[独立运维入口<br/>/api/admin/conversations /agent-runs /trace] --> OPQ[OperationsContextQueries<br/>每方法先 requireAdmin]
    OPQ --> DB
    OPQ --> PROJ[响应投影白名单<br/>Run 排除 messagesSnapshot/pendingTool<br/>Trace 屏蔽原始 input/output]
```

- `OwnedSession(id, ownerUserId)` / `OwnedRun(session, run snapshot)` 是「已通过归属校验」的 capability；构造器包私有，调用方不能凭裸 ID 伪造。`UserTurnContexts.createSession` / `requireForAppend` 校验当前用户是属主；`createRun` 保证 run 属主与 session 一致；`requireForControl` 用 `AgentRunMapper.selectOwnedById` 同时校验 `run.user_id == 当前用户`、`session.user_id == 当前用户`、`run.user_id == session.user_id`，不存在/非本人/孤儿/冲突一律 A0004（会话入口是 Q2001）。
- 所有 confirm/cancel 的 SQL 条件都带 `user_id`（以及 `EXISTS` 会话属主一致），并发第二个 confirm 只有 0 行；`ArchitectureGuardTest` 锁定 `ConfirmManager` 不得再提供裸 ID `loadResumable`。
- **Trace 归属**：`trace_run` 本身没有 `user_id`，归属通过 `biz_id` 推导。QA 的 `biz_id=qa_session.id`；AGENT 的 `trace_run.id == agent_run.id` 且 `biz_id=session.id`。`TraceRunMapper.selectOwned*` 只允许 `biz_type='QA'` 或 `AGENT` 且 run/session/owner 一致的行；未归属/冲突/非会话 Trace 对用户入口 fail-closed（查不到/A0004）。ADMIN 的 `/api/admin/trace/runs` 可看到包括未归属在内的数据，但 `TraceService.getOperationsRunDetail` 固定 `includePayload=false`，节点 `input/output` 不回传；用户 `/api/trace` 的节点文本预览截断到 200 字。
- **ADMIN 运维只读**：`AdminOperationsController` 只有 GET：`/api/admin/conversations`、`/conversations/{id}/messages`、`/agent-runs`、`/agent-runs/{id}`、`/trace/runs`、`/trace/runs/{id}`；不提供续写对话、confirm/cancel、记忆查询或运行快照。`OperationsRunItem` 明确排除 `messagesSnapshot`/`pendingTool`。前端 `TracePage` 用 `scope="user" | "operations"` 显式分流到 `/api/trace` 与 `/api/admin/trace`。

---

## 4. 数据模型与迁移（V1–V9）

### 4.1 单库三用

PostgreSQL 16 + `vector` + `pg_trgm` 一个实例承担三件事：

1. **业务数据**：知识库、文档、分块、会话、消息、Agent 运行、记忆、认证、组织、审计、评测、Trace。
2. **向量检索**：`kb_chunk.embedding vector(1024)` + HNSW 索引 `vector_cosine_ops`；维度绑定 `zhixing.llm.embedding.dimensions=1024`，换模型必须重建列/索引。
3. **关键词检索**：`kb_chunk.content` 上的 GIN `gin_trgm_ops` 索引；如 `zhixing.retrieve.keyword-mode=trgm` 走 `%` + `similarity()`，可切 `ilike` 保底。

### 4.2 表与迁移演进

```mermaid
erDiagram
    kb_knowledge_base ||--o{ kb_document : contains
    kb_document ||--o{ kb_chunk : chunks
    kb_knowledge_base ||--o{ kb_member : acl
    qa_session ||--o{ qa_message : messages
    qa_session ||--o{ agent_run : runs
    agent_run ||--o{ agent_run_step : steps
    qa_session ||--o{ agent_memory : source
    organization ||--o{ org_member : members
    organization ||--o{ kb_knowledge_base : owns
```

| 迁移 | 新增/变更 | 要点 |
|:--|:--|:--|
| `V1__init.sql` | 建扩展；`kb_knowledge_base`、`kb_document`、`kb_chunk`、`qa_session`、`qa_message`、`trace_run`、`trace_node` | 文档状态列、向量/trgm 双索引、Trace 边写边埋点表 |
| `V2__agent.sql` | `agent_run`、`agent_run_step` | `messages_snapshot` / `pending_tool` 为 JSONB 挂起恢复状态；step 记每轮 LLM/TOOL |
| `V3__memory.sql` | `agent_memory` | 原本无 `user_id`；v2.2 增加隔离语义 |
| `V4__auth.sql` | `auth_user`、`auth_session`、`kb_member`、`audit_event`、`api_token`；`kb.visibility`；`qa_session.user_id`、`agent_run.user_id` | 认证/ACL/审计/token 基线；session 存 token SHA-256 |
| `V5__m2.sql` | `eval_run` | 验收向导运行状态与 JSONB config/report |
| `V6__org.sql` | `organization`、`org_member`、`kb.org_id` | 组织隔离；不建 DB 外键，级联由 `OrgService`/`KbService` 收口 |
| `V7__intent_route.sql` | `intent_route` | keywords/examples/target_kb_ids 用 JSONB（非 PG 数组） |
| `V8__user_ownership_expand.sql` | `agent_memory.user_id`、所有权索引、数据回填与 `QUARANTINED` | 可重复执行；只回填唯一可证明属主；冲突/无主不猜测 |
| `V9__user_ownership_validate.sql` | `chk_memory_status`、`chk_memory_active_owner` | CHECK 状态枚举 + `ACTIVE` 必有属主；先 `NOT VALID` 再 `VALIDATE` |

当前共有 19 个实体类（`zhixing-core/src/main/java/com/zhixing/dao/entity/`），与上述表一一对应；`trace_run` 没有独立 `user_id` 列，归属依赖业务关联（见 §3.5）。JSONB 列（`qa_message.sources`、`agent_run.messages_snapshot/pending_tool`、`eval_run.config/report`、`audit_event.detail`、`intent_route` 三列等）统一用 `JsonbTypeHandler` 以 `Types.OTHER` 写入，避免 PG 拒绝 varchar→jsonb 隐式转换。

上线/迁移顺序（V8 注释与 `scripts/verify-ownership-migration.sh`）：已有库 `V8 → 部署隔离代码 → 重跑 V8 → 数据核查 → V9 → 显式重开长期记忆`。`verify-ownership-migration.sh` 在 scratch 库执行 V1–V7 → legacy fixture → V8 ×2 → expand 断言 → V9 → validate 断言，验证幂等与冲突隔离。

---

## 5. 前端控制台、配置、本地运行、测试与评测

### 5.1 前端结构与「三页」的真实形态

技术栈：React 18 + TypeScript + Vite 5 + Tailwind CSS，`react-router-dom`，无额外状态管理库；`fetch` 手动读流解析 SSE。

```mermaid
flowchart TD
    APP[App.tsx] --> LOGIN["/login<br/>LoginPage + SetupWizard 首启"]
    APP --> AUTH["RequireAuth → Shell<br/>顶栏组织徽标/退出 + 左侧导航"]
    AUTH --> CHAT["/chat ChatPage<br/>RAG 问答 + Agent 模式"]
    AUTH --> KB["/kb KbPage<br/>库/上传/文档轮询/组织筛选"]
    AUTH --> TRACE["/trace TracePage scope=user"]
    AUTH --> ADM[RequireAdmin]
    ADM --> EVAL["/eval EvalPage<br/>验收向导 配置→运行→报告"]
    ADM --> ADMIN["/admin/*<br/>users / orgs / kb-perms / audit / routes / health / trace"]
```

- **基础三页**（v0.1 起的核心）：
  - `pages/ChatPage.tsx`：会话侧栏 + 消息流 + 输入框，`ChatInput` 切换 `rag`/`agent` 模式；RAG 逻辑抽到 `hooks/useRagTurn.ts`，Agent 生命周期与时间线在 `hooks/useAgentRun.ts` + `lib/agentTimeline.ts`；`AgentConfirmModal` 展示确认请求；`ToolTimeline` 折叠 thinking/工具步骤。
  - `pages/KbPage.tsx`：知识库下拉（跨页共享 `localStorage` 键 `zhixing.activeKbId`）、上传、删除确认、组织视角过滤（全部/未归属/我所属组织，纯前端过滤）、文档进行中状态每 2s 轮询直到终态。生命周期结束后自动重新拉取；组织成员数据来自 `/api/auth/me` 的 `orgs`。
  - `pages/TracePage.tsx`：run 列表 30s 静默轮询，展开拉节点耗时瀑布与 input/output 预览；`scope` 属性决定走 `/api/trace` 还是 `/api/admin/trace`（管理后台里是运维只读视图，不显示节点原文）。
- **v2 增补页面**：
  - `/login` 唯一免守卫页；`setup-status.needSetup=true` 时渲染 `SetupWizard`（创建首个 ADMIN，可选演示库）。
  - `/eval` 验收向导（仅 ADMIN 导航显隐，后端 `requireKbAdmin` 是真正权限）：配置（选库 + 评估集路径或粘贴 jsonl）→ 运行（2s 轮询）→ 报告（Hit@5/Recall@5/MRR@10、分层、语料规模、环比 delta、客户端 CSV 导出）。
  - `/admin` 管理后台壳，7 个子页：`users` 用户管理、`orgs` 组织管理、`kb-perms` 库权限、`audit` 审计查询/CSV 导出、`routes` 意图路由配置与试测、`health` 系统健康、`trace` 运维 Trace（`scope="operations"`）。
  - 未知路由与非 ADMIN 访问管理页都落到 `ForbiddenPage`。
- **HTTP/SSE 基础设施**：
  - `lib/auth.ts`：token 存 `localStorage`（`zhixing.auth.token`），自动加 `Authorization: Bearer`，401 广播 `zhixing:unauthorized` 清会话；`AuthContext` 监听事件并维护 `user/loading`；`RequireAuth`/`RequireAdmin` 做体验层守卫。
  - `lib/api.ts`：统一 `request`（解析 `Result`）；`consumeSseResponse` 用 `fetch` + `ReadableStream` + `TextDecoder({stream:true})` 逐 chunk 喂 `lib/sse.ts`（`feedSse` 处理粘包/半包/帧状态跨 chunk 保留；与后端 SSE 解析器同构）；收到 `done` 即断流，EOF 没见 `done` 走 `onProtocolViolation`；RAG 与 Agent 两套事件分发。
  - `lib/json.ts`：`parseJsonPreservingIds` 二次保护雪花 ID 精度；`parseResult` 把 `code !== "0"` 转 `ApiError`；`lib/errors.ts` 把 A/B/C 三段错误码映射成用户文案（C 段从 `C0001` 的 message 标签反推限流/鉴权/服务端）。
- **前端 mock 双态（本地联调必读）**：`lib/authApi.ts` 的 `isAuthMockEnabled()` 判定是 `import.meta.env.VITE_AUTH_MOCK !== "false"`，即**默认走 mock**。`authMock` / `v2Mock` 被 `authApi`、`evalApi`、`adminApi` 的用户/库权限/健康部分使用；`adminApi` 的审计与 `orgApi` / `routeApi`、主 `api.ts` 始终直连真实后端。**接真实后端本地开发要显式设置 `VITE_AUTH_MOCK=false`**。

### 5.2 配置与本地运行

- **后端配置**：`zhixing-bootstrap/src/main/resources/application.yaml`
  - 端口 `9090`；数据源 `PG_URL/PG_USER/PG_PASSWORD`（默认 `jdbc:postgresql://127.0.0.1:5432/zhixing`）。
  - LLM：`deepseek` 主力、`zhipu` 备选与 embedding（`embedding-3`，`dimensions=1024`）；`siliconflow` 可作 embedding 备胎；`chat.primary/fallback`、`first-token-timeout-ms=15000`、熔断 `3 次 / 30s / 半开 1 次`；`embedding.batch-size=16`。
  - 其他关键开关：`storage.type=local|minio`、`agent.mcp.enabled=false`、`route.enabled=true`、`memory.long-term.enabled=${LONG_TERM_MEMORY_ENABLED:false}`、`eval.enabled=false`、`trace.enabled=true`、各线程池参数。
- **本地运行步骤**（与 README 一致但以代码校验为准）：
  1. 启动 PostgreSQL（两种方式）：
     - 推荐：`docker compose up -d db` 或 `scripts/dev-up.sh`（只起 db 并等健康）。Compose 的 db 用 `docker-entrypoint-initdb.d` 在**数据卷为空时**按 V1→V9 自动执行；已有卷不会重跑。
     - 或手工 `docker run ... pgvector/pgvector:pg16`，创建数据库后按顺序 `for f in zhixing-bootstrap/src/main/resources/db/V*.sql; do psql ... -f "$f"; done`。
  2. 配置 `.env`（从 `.env.example` 复制）并 `source .env`：`DEEPSEEK_API_KEY`、`ZHIPU_API_KEY`，可选 `SILICONFLOW_API_KEY`、PostgreSQL 覆盖、`LONG_TERM_MEMORY_ENABLED`。
  3. 后端：`./mvnw spring-boot:run`（根 pom 已把工作目录钉在项目根，单模块 `-pl` 启动不漂移）；或全容器 `docker compose up -d --build app`。健康检查 `curl http://localhost:9090/api/health`。
  4. 前端：`cd frontend && npm install && VITE_AUTH_MOCK=false npm run dev`。Vite 配置端口 **5174**（`strictPort: true`，不是 README 里的 5173），`/api` 代理到 `http://localhost:9090`，可用 `VITE_PROXY_TARGET` 覆盖代理目标（纯 mock 走查指向死端口避免 mock token 触发 401）。
  5. 可选 MCP 演示：`cd mcp-server-demo && npm install`，再把 `zhixing.agent.mcp.enabled=true`（默认 `false`）。
- **Docker**：`Dockerfile` 多阶段构建 JDK 17，可执行 jar 在 `zhixing-bootstrap/target/zhixing-bootstrap-0.0.1-SNAPSHOT.jar`；compose 挂载 `zhixing-pg-data` 与 `zhixing-app-data:/app/data`，`PG_URL` 指向 db 容器。

### 5.3 测试与 CI 入口

`.github/workflows/ci.yml` 是权威门禁：

- **Backend tests**：启动 `pgvector/pgvector:pg16` service（5432/zhixing）→ 安装 `psql` → 顺序执行 `V*.sql` → `./mvnw -B test`。
  - 本地跑后端全量测试前同样需要先准备 PostgreSQL 并执行 V1–V9（仓库有大量 `@SpringBootTest` 真库集成测试）。
  - 联网/写库冒烟由环境变量门控，默认跳过（CI/零密钥环境应为绿）：`LLM_SMOKE=true` 跑 `LlmSmokeTest`/`LlmZhipuPrimarySmokeTest`；`INGEST_SMOKE=true` 跑 `IngestSmokeTest`（需 `ZHIPU_API_KEY`）；`EVAL_RUN=true` 跑 `EvalRunner`（需 `zhixing.eval.kb-id` 与评估集）。
  - 不需要真实 Key 但依赖真库的重点回归：`ConversationOwnershipIntegrationTest`、`MemoryOwnershipIntegrationTest`、`OrgIntegrationTest`、`AdminKbPermissionIntegrationTest`、`ConfirmConcurrencyTest`、`AuditWiringIntegrationTest`、`EvalRunLifecycleIntegrationTest`，以及反射守卫 `ArchitectureGuardTest`。
- **Frontend build and tests**：Node 20 → `npm ci` → `npm run build`（`tsc -b && vite build`，已含类型检查）→ `npm test`（`vitest run`，环境 `node`，用例 `src/**/*.test.ts(x)`，含 SSE 分帧、错误映射、时间线归约、守卫/页面渲染等）。
- 仓库其他入口：
  - `scripts/acceptance.sh`：端到端验收脚本（需要已启动服务、PG 容器、真实 key，脚本引用的 `docs/scenario/docs` 场景材料不在仓库内，属本地演练工具）。
  - `scripts/verify-ownership-migration.sh`：V8/V9 迁移独立验证（scratch 库 + `legacy-fixture.sql` + 断言 SQL）。
  - `scripts/make-ingest-ready.py`：把本地场景文档清洗为入库版本（`docs/` 按约定不入库）。

### 5.4 评测入口（两层）

1. **离线评测内核**（生产类路径内）：`core/eval/EvalMetrics`（Hit@K / Recall@K / MRR@K 纯函数）与 `EvalSetSupport`（jsonl 解析：`query`、`expected_doc_ids`、`difficulty`、`history`、`expected_intent`；按 easy/medium/hard 分层聚合）。无 Spring 依赖，可离线单测。
2. **运行入口**：
   - **评测旁路 HTTP**：`EvalController` 仅当 `zhixing.eval.enabled=true` 时注册，`POST /api/eval/retrieve` 需要 `X-Eval-Key` 且 `EvalService` 还过 `PermissionService.requireAccess`，返回双通道原始结果 + 融合结果 + 可选重写产物，用于调参裁决；默认关闭时接口不存在。
   - **验收向导**：`EvalRunController` 始终存在（`POST/GET /api/eval/runs*`），`EvalRunService.start` 要求 `requireKbAdmin` 与 `setPath`/`setJson` 二选一（`setPath` 限制仓库内相对 `.jsonl`），落 `eval_run(RUNNING)` 与 `EVAL_RUN` 审计后交 `eval-pool` 异步 `EvalRunExecutor` 逐题执行（多轮用例先走真实 `QueryRewriter`），报告含整体/分层 `hitAt5/recallAt5/mrrAt10`、语料快照、与同库上一个 COMPLETED 运行的 `delta`，带 `expected_intent` 时追加路由命中率；成功后 COMPLETED，失败 FAILED + FAIL 审计。
   - **测试 Runner**：`zhixing-bootstrap/src/test/java/com/zhixing/core/eval/EvalRunner.java`，`EVAL_RUN=true ./mvnw test -Dtest=EvalRunner`，读 `zhixing.eval.set-path` 与 `zhixing.eval.kb-id`，逐题检索并打印指标与未命中明细（`[MISS]`）。内置评估集与演示语料未随仓库分发（`/docs/` 不入库）。
   - 前端 `/eval` 页面即验收向导 UI，调用 `EvalRunController`。

---

## 6. 建议的源码阅读路线

按「先骨架协议 → 跟一条请求 → 再看横切能力 → 最后前端」的顺序，遇到类可直接对照本文第 3 节。

### 第 0 站：先看契约与配置（约 15 分钟）

1. `CONTEXT.md`（领域词汇，尤其归属/运维只读/隔离记忆）
2. 根 `pom.xml` 与四个模块 `pom.xml`（依赖方向）
3. `zhixing-bootstrap/src/main/resources/application.yaml`（所有开关与默认值）
4. `.github/workflows/ci.yml`（仓库如何被验证）
5. `docker-compose.yml`、`.env.example`（运行形态）

### 第 1 站：统一协议与基础设施（framework）

| 顺序 | 文件 | 看什么 |
|:--|:--|:--|
| 1 | `zhixing-framework/.../common/Result.java`、`ErrorCode.java`、`GlobalExceptionHandler.java` | `code="0"` 协议、A/B/C/K/Q 分段、HTTP 状态例外 |
| 2 | `common/auth/CurrentUser.java`、`AuthContext.java`、`AuthChannel.java` | 请求身份 ThreadLocal 生命周期、WEB/API 渠道 |
| 3 | `infra/sse/SseEventSink.java`、`SseEmitterSink.java` | 断连只停外发、服务端继续落库 |
| 4 | `config/JacksonConfig.java`、`RetrievalPoolConfig.java`、`IngestPoolConfig.java`、`AgentPoolConfig.java`、`MemoryPoolConfig.java`、`EvalPoolConfig.java` | Long→String、线程池隔离设计 |

### 第 2 站：模型客户端（zhixing-llm）

1. `infra/llm/ChatClient.java`、`StreamCallback.java`、`EmbeddingClient.java`、`RerankClient.java`、`dto/`（先看接口与数据结构）
2. `infra/llm/ErrorType.java` → `AbstractOpenAIStyleChatClient.java`（模板方法、SSE 收尾、HTTP 200 error 处理）
3. `infra/llm/OpenAiStyleSseParser.java`（纯函数）、`ToolCallAggregator.java`（tool_calls 增量按 index 分桶）
4. `infra/llm/DeepSeekChatClient.java` / `ZhipuChatClient.java`（差异钩子）
5. `infra/llm/ResilientChatDecorator.java` + `config/ResilientConfig.java`（候选链、首包超时、隔离旧流、三态熔断）
6. `config/LlmClientConfig.java`、`ResilientEmbeddingDecorator.java`、`ZhipuEmbeddingClient.java`（embedding 备胎与维度守卫）
7. `config/MockLlmConfig.java`（`mock-llm` profile 的桩，调试事件序用）

### 第 3 站：数据库与检索 SQL（dao + migrations）

1. `zhixing-bootstrap/src/main/resources/db/V1__init.sql` → `V2` → … → `V9`（边看边画表关系；重点 V1 的 `kb_chunk` 双索引、V2 的两列 JSONB 挂起快照、V4 的认证/ACL、V6 组织、V8/V9 归属）
2. `dao/handler/JsonbTypeHandler.java`
3. `dao/mapper/RetrievalQueryMapper.java`（向量/trgm/多关键词 SQL）、`KbChunkMapper.java`（`?::vector` 批量插入）
4. `dao/mapper/QaSessionMapper.java`、`AgentRunMapper.java`（owner-scoped 查询与 confirm/cancel CAS）、`AgentMemoryMapper.java`（本人 ACTIVE、原子 SUPERSEDE/retract）、`TraceRunMapper.java`（Trace 归属 join）
5. `dao/entity/` 按需翻（共 19 个）

### 第 4 站：按请求链路读核心引擎（重点）

**A. 入库**
1. `service/KbService.java`（`upload` 权限/判重/落盘/异步入库；`replaceChunks` 事务）
2. `core/ingest/IngestionPipeline.java`（状态机、分批重试、安全错误文案）
3. `core/ingest/FixedSizeChunker.java`（五规则）、`TikaDocumentParser.java`、`DocumentStatus.java`
4. `infra/storage/FileStorage.java` → `LocalFileStorage.java` → `MinioFileStorage.java`

**B. 检索与 QA**
1. `controller/QaController.java` → `service/QaService.java`（先读 `streamQa`/`runQa`/`finish` 主流程，再回头看 prompt/多轮辅助方法）
2. `core/memory/SessionMemory.java` → `Summarizer.java` → `LlmQueryRewriter.java` → `NoopQueryRewriter.java`
3. `service/IntentRouter.java` → `IntentRouteService.java`（意图路由三级）
4. `core/retrieval/RrfFuser.java`（纯函数）→ `RetrievalEngine.java`（并行、降级、trace 节点）
5. `infra/vector/PgVectorStore.java`、`infra/keyword/PgTrgmSearch.java`
6. `core/memory/LongTermMemoryService.java` → `MemoryArbiter.java` → `MemoryWriter.java` → `PersonalMemory.java`
7. `zhixing-core/src/main/resources/prompts/` 下的 `rag-system-v1.md`、`rag-v0.md`、`rewrite-v1.md`、`summarize-v1.md`、`memory-arbiter-v1.md`

**C. Agent**
1. `controller/AgentController.java` → `service/AgentService.java`（`run` / `confirm` / `cancel` / `launch`，注意身份传播与 trace 续号）
2. `core/agent/ReActEngine.java`（核心循环与三条不变式）
3. `core/agent/Tool.java`、`ToolRegistry.java`、`ToolExecutor.java`、`ContextManager.java`、`ConfirmManager.java`、`AgentCancellation.java`、`AgentRunContext.java`
4. `service/agenttools/GetCurrentTimeTool.java` → `SearchKnowledgeTool.java` → `ListDocumentsTool.java` → `DeleteDocumentTool.java`
5. `infra/mcp/McpBootstrap.java` → `McpClient.java` → `McpToolAdapter.java`，再对照 `mcp-server-demo/server.mjs`

**D. 认证、权限、归属、运维**
1. `zhixing-bootstrap/.../web/AuthFilter.java` → `service/AuthService.java` → `ApiTokenService.java`
2. `service/PermissionService.java` → `PermissionServiceImpl.java`（规则以实现为准）
3. `service/OrgService.java`（组织/成员/库归属与越权封堵）
4. `core/ownership/` 全部文件（先 `package-info.java`，再 `OwnedSession`/`OwnedRun` → `UserTurnContexts`/`UserContextQueries` → `MyBatisUserTurnContexts`；运维侧 `OperationsContextQueries`/`MyBatisOperationsContextQueries`）
5. `controller/AdminOperationsController.java` → `service/TraceService.java` → `controller/TraceController.java`
6. `service/AdminUserService.java`、`AdminKbAdminService.java`、`AdminHealthService.java`、`AuditRecorderImpl.java`、`AuditQueryService.java`、`AuditAction.java`
7. 回到 `QaService` / `AgentService` / `SessionMemory` / `MemoryWriter` 二刷，观察 `OwnedSession`/`OwnedRun` 如何贯穿

**E. 横切旁路**
- 观测：`infra/trace/TraceRecorder.java` → `TraceContext.java` → `TraceService.java`
- 评测：`core/eval/EvalMetrics.java` → `EvalSetSupport.java` → `service/EvalService.java` → `EvalRunService.java` → `EvalRunExecutor.java` → `bootstrap/.../test/.../core/eval/EvalRunner.java`
- 调试/种子：`service/DemoSeedService.java`、`core/agent/ContextManager.java`

### 第 5 站：Controller 与启动装配（bootstrap）

1. `ZhixingApplication.java`（`@MapperScan("com.zhixing.dao.mapper")`）
2. `controller/KbController.java`、`QaController.java`、`AgentController.java`、`AuthController.java`、`EvalController.java`、`EvalRunController.java`、`Admin*Controller.java`、`OrgController.java`、`IntentRouteController.java`、`LlmExceptionHandler.java`
3. `config/AuthWebConfig.java`、`zhixing-framework/.../config/WebConfig.java`
4. `resources/application.yaml`、`resources/db/`、`resources/demo/`
5. `web/AuthFilter.java` 再读一遍（认证链是所有请求的入口）

### 第 6 站：前端（对照契约）

| 顺序 | 文件 | 看什么 |
|:--|:--|:--|
| 1 | `frontend/src/main.tsx` → `App.tsx` | 路由树、Shell、Nav、RequireAuth/RequireAdmin |
| 2 | `auth/AuthContext.tsx`、`auth/RequireAuth.tsx`、`auth/RequireAdmin.tsx`、`lib/auth.ts`、`lib/authApi.ts` | token 生命周期、401 全局拦截、首启向导、mock 开关 |
| 3 | `lib/json.ts`、`lib/errors.ts`、`lib/sse.ts`、`lib/api.ts` | Result/错误映射/SSE 分帧/RAG 与 Agent 事件分发 |
| 4 | `pages/ChatPage.tsx` → `hooks/useRagTurn.ts` → `hooks/useAgentRun.ts` → `lib/agentTimeline.ts` | 两种对话回合、确认弹窗、时间线归约 |
| 5 | `pages/KbPage.tsx` + `components/UploadZone/DocumentTable/ConfirmDialog` | 上传/轮询/删除/组织筛选 |
| 6 | `pages/TracePage.tsx` | `scope=user/operations` 分流与节点瀑布 |
| 7 | `pages/EvalPage.tsx` + `components/eval/*` + `lib/evalApi.ts` | 验收向导三步与 report 解析 |
| 8 | `pages/admin/*` + `lib/adminApi.ts`、`lib/orgApi.ts`、`lib/routeApi.ts` | 管理后台各子页与真实/mock 门面 |
| 9 | `pages/LoginPage.tsx` + `auth/SetupWizard*.tsx` | 登录/首启向导 |

### 第 7 站：用测试当可执行文档

- 后端单测：`core/agent/ReActEngineTest`、`core/retrieval/RrfFuserTest`、`core/ingest/FixedSizeChunkerTest`、`core/memory/LongTermMemoryServiceTest`、`core/memory/MemoryArbiterTest`、`service/QaServiceTest`、`service/AgentServiceConfirmCasTest`、`service/PermissionServiceImplTest`、`service/IntentRouterTest`
- 真库/集成：`ConversationOwnershipIntegrationTest`、`MemoryOwnershipIntegrationTest`、`OrgIntegrationTest`、`AdminEndpointsMatrixTest`、`AdminKbPermissionIntegrationTest`、`ConfirmConcurrencyTest`、`EvalRunLifecycleIntegrationTest`、`UnknownPathNotFoundTest`
- 架构守卫：`ArchitectureGuardTest`
- 前端：`lib/sse.test.ts`、`lib/agentTimeline.test.ts`、`lib/errors.test.ts`、`auth/guard.test.tsx`、`MessageBubble.test.tsx`、`TracePage.test.tsx`、`AdminPages.test.tsx`、`EvalPage.test.tsx`、`OrgPages.test.tsx`、`RoutePages.test.tsx`

---

## 7. 读代码时最常见的四个误解

1. **「权限在 controller」——不是**。Controller 只做参数/协议；权限判定全部在 service 入口的 `PermissionService`（或各管理 service 的 `requireSystemAdmin`/`requireOrgAdmin`）。SSE、文件、Agent 工具路径因此天然同权。
2. **「会话/运行按 ID 查就行」——不行**。v2.2 起必须通过 `core/ownership` 的 capability：`requireForAppend` / `requireForControl` 同时校验 owner 与 session 一致性；ADMIN 在用户入口也没有跨用户权限，只能走独立的 `/api/admin/*` 运维只读查询。
3. **「长期记忆是一个全局偏好池」——不是**。默认关闭；开启后 `ACTIVE` 必须带 `user_id`，查询只查 `user_id = 本人 AND status='ACTIVE'`；历史无主/冲突记忆永久 `QUARANTINED`，不能通过重跑迁移或回滚开关复活成全局记忆。
4. **「SSE 客户端断开就等于请求取消」——QA 不是这样**。`SseEmitterSink` 只停外发，服务端继续生成并把 `sources`/`error` 与 `done` 走完、把消息落库；Agent 断连/超时则额外触发协作取消。两边都遵守「每条流恰好一个终态 + done」。

---

## 8. 文档漂移提示（截至当前 `main`）

读源码时如果发现下面这些地方和 README / package-info 对不上，以代码为准：

- README 写前端地址 `http://localhost:5173`，实际 `frontend/vite.config.ts` 固定 **5174**（`strictPort`）；后端 CORS 同时放行 5173/5174。
- README 多处称前端为「三页控制台」，实际保留三页核心（聊天/知识库/Trace）之外，已新增登录/首启向导、`/eval` 验收向导与 `/admin/*` 七个管理子页。
- README 项目结构把 `prompts` 写在 `zhixing-bootstrap`，实际在 `zhixing-core/src/main/resources/prompts/`。
- README Roadmap 仍把 v2.1 标为「当前」、v2.2 标为 🚧，但 `main` 已合入 v2.2 的归属 seam、V8/V9、独立 ADMIN 运维只读接口与相关测试。
- README 未提示前端默认 `VITE_AUTH_MOCK` 开启（真实后端联调需 `VITE_AUTH_MOCK=false`）。
- `zhixing-core/.../service/package-info.java` 仍写「阶段 3 的 AgentService 将落位于此」（已落位）；`dao/package-info.java` 写「七表实体」（实际 19 个实体）；`core/memory/package-info.java` 未提长期记忆；`infra/storage/package-info.java` 写「只有本地磁盘实现」（已有 MinIO 双实现）；`PermissionService.accessibleKbIds` 接口注释写「ALL ∪ 直属成员」（实际 SQL 还含组织成员库，见 `KbKnowledgeBaseMapper.selectAccessibleIds`）。
- `mcp-server-demo/README.md` 里 `kb_stats` 仍写「后端 `/api/kb` 列表接口尚未提供」，但当前 `KbController.listKb` 已提供（工具会按真实响应走）。
