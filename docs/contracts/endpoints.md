# 知行全端点契约（endpoints · v1.0.2）

> 本契约为知行全部 HTTP 端点的冻结规格：方法 / 路径 / 鉴权 / 入参出参逐字段 / Result 包装例外 / 特殊语义。后端 Controller 实现与前端 service 层均以本契约为唯一依据。
> 冻结依据：全部 Controller（21 个）+ DTO/VO 类 + 全局异常处理逐字通读；前端 services 层交叉验证。

## 0. 全局约定

### 0.1 服务上下文

- 统一 context-path：`/api/zhixing`（下文所有路径均为 context-path 之后的相对路径，拼接方式：`/api/zhixing` + 相对路径）。
- 后端包名根：`com.zhixing.*`；所有 Controller 位于 zhixing-bootstrap 模块，按业务域分包（rag/knowledge/user/admin/ingestion/audit）。

### 0.2 统一响应包装 `com.zhixing.framework.convention.Result<T>`

所有端点默认以 `Result<T>` 包装返回（个别例外见 §0.5）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `code` | String | `"0"` 表示成功（常量 `Result.SUCCESS_CODE`），其他为错误码 |
| `message` | String | 结果描述；失败时为错误原因 |
| `data` | T | 业务数据，失败时为 null |
| `requestId` | String | 请求追踪 ID（当前实现未填充，字段保留） |
| `isSuccess()` | boolean | `code == "0"` |

成功构造（`com.zhixing.framework.web.Results`）：`Results.success()` → `{code:"0"}`；`Results.success(data)` → `{code:"0", data:...}`。注意：成功时 `message` 与 `requestId` 不输出值（字段存在但为 null）。

### 0.3 错误码（`com.zhixing.framework.errorcode.BaseErrorCode`）

| 错误码 | 含义 |
|---|---|
| `A000001` | 用户端错误（CLIENT_ERROR，参数校验失败/未登录/无角色/幂等冲突均落到此码） |
| `A000100` ~ `A000151` | 用户注册/用户名/密码/手机号类（A000110 用户名校验失败、A000111 用户名已存在、A000112 敏感词、A000113 特殊字符、A000120 密码校验失败、A000121 密码长度不够、A000151 手机号格式） |
| `A000200`/`A000201` | 幂等 Token 为空 / 已被使用或失效 |
| `A000300` | 查询数据量超过最大限制 |
| `B000001` | 系统执行出错（SERVICE_ERROR，未捕获异常兜底） |
| `B000100` | 系统执行超时 |
| `C000001` | 调用第三方服务出错 |

### 0.4 异常体系与全局处理器（`com.zhixing.framework.web.GlobalExceptionHandler`，`@RestControllerAdvice`）

业务异常基类 `com.zhixing.framework.exception.AbstractException`（持有 `errorCode`、`errorMessage`），三个子类：`ClientException`（默认码 A000001）、`ServiceException`、`RemoteException`。

| 拦截异常 | 返回 |
|---|---|
| `MethodArgumentNotValidException` | `Result{code:"A000001", message: 第一个字段错误的 defaultMessage}` |
| `AbstractException` 及子类 | `Result{code: ex.errorCode, message: ex.errorMessage}`（空值回落 B000001/系统执行出错） |
| `NotLoginException` | `Result{code:"A000001", message:"未登录或登录已过期"}` |
| `NotRoleException` | `Result{code:"A000001", message:"权限不足"}` |
| `MaxUploadSizeExceededException` | `Result{code:"A000001", message:"上传文件大小超过限制，单个文件最大允许 50MB"}` 或 `"上传请求大小超过限制，单次请求最大允许 100MB"`（取 `spring.servlet.multipart.max-file-size` / `max-request-size` 配置） |
| `Throwable`（兜底） | `Result{code:"B000001", message:"系统执行出错"}` |

所有异常响应 HTTP 状态码均为 200（前端靠 `code !== "0"` 判错）。

### 0.5 不走 `Result` 包装的端点（需在施工时单独处理）

| 端点 | 产出形态 |
|---|---|
| `GET /rag/v3/chat` | `SseEmitter` 流（见 [sse-protocol.md](./sse-protocol.md)） |
| `GET /knowledge-base/docs/{docId}/file` | 二进制流直写 `HttpServletResponse`（void，无包装） |
| `PUT /intent-tree/{id}` | void，无包装（HTTP 200 空体） |
| `DELETE /intent-tree/{id}` | void，无包装 |
| `POST /intent-tree/batch/enable` | void，无包装 |
| `POST /intent-tree/batch/disable` | void，无包装 |
| `POST /intent-tree/batch/delete` | void，无包装 |

### 0.6 鉴权体系（`com.zhixing.user.config.SaTokenConfig`）

拦截器链（按注册顺序）：

1. **SaToken 登录拦截器**（`SaInterceptor`）：`StpUtil.checkLogin()`，拦截 `/**`，白名单 `excludePathPatterns("/auth/**", "/error")`。额外放行两类请求：`DispatcherType.ASYNC` 异步调度（SSE 完成回调）与 `OPTIONS` 预检。
2. **体验环境只读拦截器**（`com.zhixing.rag.config.DemoModeInterceptor`）：拦截 `/**`，同样排除 `/auth/**`、`/error`。行为见 §0.7。
3. **用户上下文拦截器**（`com.zhixing.user.config.UserContextInterceptor`）：`StpUtil.getLoginIdAsString()` → 查用户表 → 填充 `UserContext`（`userId/username/role/avatar`，avatar 为空回落默认头像 URL），`afterCompletion` 清理 ThreadLocal。同样跳过 ASYNC 与 OPTIONS。

Sa-Token 配置（application.yaml）：

```yaml
sa-token:
  token-name: Authorization   # 请求头名，值为裸 token（无 Bearer 前缀）
  timeout: 2592000            # 30 天
  is-concurrent: true         # 允许多端并发登录
  is-share: false             # 每次登录签发新 token
  token-style: simple-uuid
```

角色要求汇总：仅用户管理 4 个端点显式 `StpUtil.checkRole("admin")`（见 §1）；其余全部端点（含 `/admin/**`）只要求登录态，无后端角色校验（admin 界面隔离由前端路由守卫承担）。

### 0.7 demo 模式（体验环境只读）

开关：`zhixing.demo-mode: false`（`com.zhixing.rag.config.DemoModeProperties`，默认 false）。开启后：

- `OPTIONS` 与 GET（SSE 路径除外）直接放行；
- `GET /rag/v3/chat`（SSE 白名单集合 `SSE_PATHS = {"/rag/v3/chat"}`）：HTTP 200、`Content-Type: text/event-stream;charset=UTF-8`、`Cache-Control: no-cache`、`Connection: keep-alive`，直接写出两条事件后关闭：
  ```
  event: reject
  data: {"type":"response","delta":"体验环境仅支持查询操作"}

  event: done
  data: "[DONE]"
  ```
- 其余非 GET 请求（写操作）：HTTP 200，`application/json;charset=UTF-8`，body 为 `Result{code:"A000001", message:"体验环境仅支持查询操作"}`（无 data）。

### 0.8 幂等注解（`com.zhixing.framework.idempotent.IdempotentSubmit`）

- 分布式锁实现（Redisson `tryLock`），锁 key：
  - 指定 `key` SpEL 时：`idempotent-submit:key:{SpEL求值结果}`；
  - 未指定时：`idempotent-submit:path:{servletPath}:currentUserId:{userId}:md5:{Gson(参数)的MD5}`。
- 抢锁失败抛 `ClientException(message)`（码 A000001），默认 message `"您操作太快，请稍后再试"`。
- 评测模式（`zhixing.eval.enabled=true`）下所有幂等切面直接放行（`proceed()` 短路）。
- 使用点：`GET /rag/v3/chat`（key = 用户 ID）与 `POST /rag/v3/stop`（默认 key）。

### 0.9 条件装配端点

| 端点 | 条件 |
|---|---|
| `GET /rag/eval` | `@ConditionalOnProperty(prefix="zhixing.eval", name="enabled", havingValue="true")`，默认不装配 |

### 0.10 分页请求与分页响应

继承 `com.baomidou.mybatisplus.extension.plugins.pagination.Page` 的 Request 类（UserPageRequest / QueryTermMappingPageRequest / SampleQuestionPageRequest / KnowledgeBasePageRequest / KnowledgeDocumentPageRequest / KnowledgeChunkPageRequest / RagTraceRunPageRequest / BizChangeLogPageRequest）通过 GET query 绑定，通用参数：`current`（页码，默认 1）、`size`（页大小，默认 10）。

分页响应为 MyBatis-Plus `IPage<T>` 序列化形态：

```json
{ "records": [ ...T 数组... ], "total": 0, "size": 10, "current": 1, "pages": 0 }
```

### 0.11 通用 DTO 形状（跨域复用）

- `com.zhixing.framework.convention.SourceRef`（来源引用，`@JsonInclude(NON_NULL)`）：`index:Integer`（从 1 起）、`docId:String`、`docName:String`、`sourceType:String`（file/url/feishu）、`fileType:String`（md/xlsx/pdf/doc/图片等，网页来源可为 null）、`url:String`（url/feishu 来源有值，file 为 null）、`excerpt:String`（摘录约 100 字）。
- `com.zhixing.framework.convention.GroundingChunk`：`docName:String`、`text:String`（仅落库供推荐追问 grounding，不出现在 SSE 协议中）。
- `com.zhixing.framework.convention.ChatMessage`（内部抽象，`MessageStatus` 枚举：`NORMAL` / `INTERRUPTED` / `REJECTED`，SSE finish/cancel 载荷中的 `messageStatus` 即此枚举字符串）。
- `com.zhixing.framework.context.LoginUser`：`userId`、`username`、`role`、`avatar`。

---

## 1. 认证与用户域（AuthController、UserController，包 `com.zhixing.user.controller`）

### 1.1 POST `/auth/login` — 用户登录（免认证，白名单 `/auth/**`）

- 入参 body：`LoginRequest`
  | 字段 | 类型 | 校验 |
  |---|---|---|
  | `username` | String | 无注解 |
  | `password` | String | 无注解 |
- 语义：`StpUtil.login(userId)`，签发 simple-uuid token。
- 出参 `Result<LoginVO>`：
  | 字段 | 类型 | 说明 |
  |---|---|---|
  | `userId` | String | 用户 ID（雪花，字符串化） |
  | `role` | String | 角色（`admin` / 普通用户角色值） |
  | `token` | String | Sa-Token 令牌，后续放 `Authorization` 头 |
  | `avatar` | String | 头像 URL |
- 失败：用户名不存在/密码错误 → `ClientException`（A000001）。

### 1.2 POST `/auth/logout` — 用户登出（免认证白名单，但语义为登录后调用）

- 入参：无。
- 出参：`Result<Void>`。语义：`StpUtil.logout()` 清除会话。

### 1.3 GET `/user/me` — 当前登录用户（需登录）

- 入参：无（从 UserContext 取）。
- 出参 `Result<CurrentUserVO>`：`userId:String`、`username:String`、`role:String`、`avatar:String`。

### 1.4 GET `/users` — 分页查询用户（需登录 + **admin 角色**）

- query 参数：`current`、`size`（Page 基类）、`keyword`（String，用户名/角色模糊，可空）。
- 出参 `Result<IPage<UserVO>>`，`UserVO` 字段：`id:String`、`username:String`、`role:String`、`avatar:String`、`createTime:Date`、`updateTime:Date`。
- 无角色 → `Result{code:"A000001", message:"权限不足"}`。

### 1.5 POST `/users` — 创建用户（需登录 + **admin 角色**）

- body：`UserCreateRequest`：`username:String`、`password:String`、`role:String`、`avatar:String`（均无校验注解）。
- 出参 `Result<String>`（新用户 ID）。

### 1.6 PUT `/users/{id}` — 更新用户（需登录 + **admin 角色**）

- 路径参数：`id:String`。
- body：`UserUpdateRequest`：`username`、`password`、`role`、`avatar`（均可选更新）。
- 出参 `Result<Void>`。
- **内置 admin 保护（v1.0.2 补行为语义）**：目标为内置管理员（判定字段 `username == "admin"`，非按 ID）时拒绝全部更新动作（含改名/改密/改角色/改头像），返回 `Result{code:"A000001", message:"内置管理员账号，禁止该操作"}`；校验前置，零部分写入。

### 1.7 DELETE `/users/{id}` — 删除用户（需登录 + **admin 角色**）

- 路径参数：`id:String`。出参 `Result<Void>`。
- **内置 admin 保护（v1.0.2 同款语义）**：目标为内置管理员时拒绝删除，返回同上结构。

### 1.8 PUT `/user/password` — 修改当前用户密码（需登录，无角色要求）

- body：`ChangePasswordRequest`：`currentPassword:String`、`newPassword:String`。
- 出参 `Result<Void>`。校验旧密码错误 → ClientException。

---

## 2. RAG 问答域（RAGChatController、RAGSettingsController、SampleQuestionController、EvalController）

### 2.1 GET `/rag/v3/chat` — SSE 流式问答（需登录）★协议见 sse-protocol.md

- produces：`text/event-stream;charset=UTF-8`。
- 幂等：`@IdempotentSubmit(key = "T(com.zhixing.framework.context.UserContext).getUserId()", message = "当前会话处理中，请稍后再发起新的对话")`——同一用户同时只允许一个在途对话，冲突抛 A000001（此异常发生在 emitter 创建之前，返回 JSON Result）。
- query 参数：
  | 参数 | 必填 | 类型/默认 | 说明 |
  |---|---|---|---|
  | `question` | 是 | String | 用户问题 |
  | `conversationId` | 否 | String | 会话 ID；空则服务端生成雪花 ID 并新建会话 |
  | `deepThinking` | 否 | Boolean，默认 `"false"` | 深度思考开关 |
- 出参：`SseEmitter`（不经过 Result 包装），超时 `rag.default.sse-timeout-ms`（默认 300000ms=5 分钟）。
- 服务编排：`RAGChatService.streamChat` → 生成 taskId（雪花）→ 构造 `StreamChatEventHandler`（立即发送 `meta` 事件并注册取消任务）→ `ChatQueueLimiter.enqueue`（全局并发限流）→ `StreamChatPipeline.execute`（记忆加载→改写→意图→引导/系统问答分支→检索→流式回答）。

### 2.2 POST `/rag/v3/stop` — 停止指定流式任务（需登录）

- 幂等：`@IdempotentSubmit` 默认 key（path+userId+参数 MD5），冲突 message `"您操作太快，请稍后再试"`。
- query 参数：`taskId`（String，必填，来自 meta 事件）。
- 出参：`Result<Void>`。
- 语义：Redis 标记取消（key `zhixing:stream:cancel:{taskId}`，TTL 30 分钟）+ 发布 Redis topic `zhixing:stream:cancel` 广播全节点；本地取消 LLM 流、发送 `cancel` + `done` 事件（见 sse-protocol.md）。已完成的任务 ID 重复 stop 幂等无害。

### 2.3 GET `/rag/settings` — 系统设置只读查询（需登录）

- 入参：无。
- 出参 `Result<SystemSettingsVO>`，完整嵌套结构：

| 字段路径 | 类型 | 说明 |
|---|---|---|
| `engine.type` | String | 编排模式名小写 |
| `backends.storage.type/kbBucket/assetBucket/endpoint/publicUrl/region` | String | 存储后端（oss 或 s3，字段随类型取对应配置） |
| `backends.vector.type` | String | 向量库类型 |
| `backends.keyword.type/uris/index/analyzer/searchAnalyzer` | String/List | 关键词检索后端（ES） |
| `backends.graph.type/baseUrl/queryMode/embeddingModel` | String | 图谱后端 |
| `rag.defaultConfig.collectionName/dimension/metricType/sseTimeoutMs` | String/Integer/String/Long | 默认向量集合与 SSE 超时 |
| `rag.features.queryRewrite/rerank/citation/contextEnrich/trace` | Boolean | 功能开关 |
| `rag.search.defaultTopK/recallBudget` | Integer | 检索预算 |
| `rag.search.scope.minIntentScore/confidenceThreshold/supplementRatio` | Double | 检索范围阈值 |
| `rag.search.channels.timeoutMs` | Long | 单通道超时 |
| `rag.search.channels.vector/keyword/graph.{enabled,weight}` | Boolean/Double | 三通道开关与权重 |
| `rag.search.channels.webSearch.{enabled,weight,count,timeoutSeconds,apiKeyConfigured}` | Boolean/Double/Integer/Integer/Boolean | 联网搜索通道（apiKey 只回是否已配置） |
| `rag.search.fusion.strategy/rrfK/rerankCandidateLimit` | String/Integer/Integer | 融合策略 |
| `rag.rateLimit.global.{enabled,maxConcurrent,maxWaitSeconds,leaseSeconds,pollIntervalMs}` | Boolean/Integer×4 | 全局限流 |
| `rag.memory.{historyKeepTurns,summaryEnabled,summaryStartTurns,summaryMaxChars,titleMaxLength}` | Integer/Boolean/Integer/Integer/Integer | 记忆策略 |
| `ai.providers.{name}.{url,apiKey,endpoints}` | String/String(脱敏)/Map | apiKey 脱敏：≤10 位全掩码 `"******"`，否则 `前6位***后4位` |
| `ai.chat/embedding/rerank/vlm` | ModelGroup | `defaultModel`、`candidates[{id,provider,model,url,dimension,priority,enabled,supportsThinking}]`、`defaultTier`、`deepThinkingTier`、`tiers{name:{candidates,timeoutMs}}`（chat/embedding/rerank/vlm 同构，可能为 null） |
| `ai.selection.{failureThreshold,openDurationMs}` | Integer/Long | 模型熔断选型 |
| `ai.stream.messageChunkSize` | Integer | SSE 消息切片大小 |
| `upload.maxFileSize/maxRequestSize` | Long | 上传限制（字节） |

### 2.4 示例问题（SampleQuestionController）

| 端点 | 方法 | 入参 | 出参 |
|---|---|---|---|
| `GET /rag/sample-questions`（需登录） | GET | 无 | `Result<List<SampleQuestionVO>>`（随机取样，欢迎页） |
| `GET /sample-questions` | GET | `current`、`size`、`keyword`（String） | `Result<IPage<SampleQuestionVO>>` |
| `GET /sample-questions/{id}` | GET | 路径 `id:String` | `Result<SampleQuestionVO>` |
| `POST /sample-questions` | POST | body `SampleQuestionCreateRequest{title,description,question}` | `Result<String>`（新 ID） |
| `PUT /sample-questions/{id}` | PUT | 路径 `id` + body `SampleQuestionUpdateRequest{title,description,question}` | `Result<Void>` |
| `DELETE /sample-questions/{id}` | DELETE | 路径 `id` | `Result<Void>` |

`SampleQuestionVO`：`id:String`、`title:String`、`description:String`、`question:String`、`createTime:Date`、`updateTime:Date`。

### 2.5 GET `/rag/eval` — 检索效果评测（需登录；**条件装配** `zhixing.eval.enabled=true` 才存在）

- query 参数：`question`（String，必填）。
- 语义：跑 改写→意图拆解→检索，不生成答案。
- 出参 `Result<EvalResponse>`：
  | 字段 | 类型 | 说明 |
  |---|---|---|
  | `retrievedDocIds` | List\<String\> | 命中业务文档码（doc_name 剥后缀），去重保序 |
  | `retrievedChunkIds` | List\<String\> | 命中 chunk id |
  | `retrievedContexts` | List\<String\> | 命中片段文本 |
  | `retrievedContextDocIds` | List\<String\> | 与 contexts 一一对应的 docId（保留 null、不去重） |
  | `mcpContext` | String | MCP 上下文（可 null） |
  | `hasMcp` | boolean | 是否有 MCP 结果 |
  | `hasKb` | boolean | 是否有知识库结果 |
  | `subIntents` | List\<String\> | 子问题列表 |
  | `intentLeafIds` | List\<String\> | 每个子问题 Top1 意图叶子节点 id |
  | `latencyMs` | long | 全链路耗时 |

---

## 3. 会话与消息域（ConversationController、MessageFeedbackController、RecommendedQuestionController）

### 3.1 GET `/conversations` — 会话列表（需登录）

- 出参 `Result<List<ConversationVO>>`：`conversationId:String`、`title:String`（空回落"新对话"由前端处理）、`lastTime:Date`。按当前用户过滤。

### 3.2 PUT `/conversations/{conversationId}` — 重命名会话（需登录）

- 路径参数：`conversationId:String`。
- body：`ConversationUpdateRequest`：`title:String`。
- 出参 `Result<Void>`。归属校验失败 → ClientException。

### 3.3 DELETE `/conversations/{conversationId}` — 删除会话（需登录）

- 路径参数：`conversationId:String`。出参 `Result<Void>`。

### 3.4 GET `/conversations/{conversationId}/messages` — 会话消息列表（需登录）

- 路径参数：`conversationId:String`。固定按 `ConversationMessageOrder.ASC` 升序。
- 出参 `Result<List<ConversationMessageVO>>`：

| 字段 | 类型 | 说明 |
|---|---|---|
| `id` | String | 消息 ID（雪花字符串） |
| `conversationId` | String | 会话 ID |
| `role` | String | `user` / `assistant` |
| `content` | String | 正文 |
| `thinkingContent` | String | 深度思考全文（可 null） |
| `thinkingDuration` | Integer | 思考耗时秒（可 null） |
| `vote` | Integer | 1 赞 / -1 踩 / null 未反馈 |
| `sources` | List\<SourceRef\> | 来源（assistant 消息，可 null） |
| `recommendedQuestions` | List\<String\> | 已生成的推荐追问（可 null） |
| `messageStatus` | String | `NORMAL` / `INTERRUPTED` / `REJECTED` |
| `createTime` | Date | 创建时间 |

### 3.5 POST `/conversations/messages/{messageId}/feedback` — 提交点赞/点踩（需登录，异步 MQ 持久化）

- 路径参数：`messageId:String`。
- body：`MessageFeedbackRequest`：
  | 字段 | 类型 | 说明 |
  |---|---|---|
  | `vote` | Integer | 1 = 赞，-1 = 踩 |
  | `reason` | String | 预设原因（可空） |
  | `comment` | String | 自由文本（可空） |
- 出参 `Result<Void>`（异步落库，立即返回）。

### 3.6 DELETE `/conversations/messages/{messageId}/feedback` — 取消反馈（需登录，异步 MQ）

- 路径参数：`messageId:String`。出参 `Result<Void>`。

### 3.7 POST `/conversations/messages/{messageId}/recommended-questions` — 生成推荐追问（需登录）

- 路径参数：`messageId:String`（assistant 消息 ID）。
- 语义：答案完成后前端手动触发；POST 幂等生成并落库，不占用 chat 流式关键路径。
- 出参 `Result<RecommendedQuestionsPayload>`（record）：`status: "SUCCESS" | "EMPTY" | "FAILED"`；`questions: List<String>`（null 归一为空数组）。前端对 FAILED 抛错进入重试态。

---

## 4. 智能体域（AgentProfileController）

### 4.1 GET `/agents` — 智能体列表（需登录）

- 出参 `Result<AgentProfileListVO>`：
  | 字段 | 类型 | 说明 |
  |---|---|---|
  | `mode` | String | 槽位模式标识 |
  | `effectiveSlotTotal` | Integer | 生效槽位总数 |
  | `agents` | List\<AgentProfileVO\> | 列表 |

`AgentProfileVO`：`id:String`、`name:String`、`description:String`、`avatar:String`、`builtin:Boolean`（内置回落智能体）、`active:Boolean`（当前激活）、`effectiveSlots:Integer`、`inactiveSlots:Integer`、`createTime:Date`、`updateTime:Date`。

### 4.2 POST `/agents` — 创建智能体（需登录）

- body：`AgentProfileSaveRequest`：`name:String`、`description:String`、`avatar:String`。
- 出参 `Result<String>`（新 ID）。

### 4.3 PUT `/agents/{id}` — 更新名称与描述（需登录）

- 路径参数：`id:String`；body 同 `AgentProfileSaveRequest`。出参 `Result<Void>`。

### 4.4 DELETE `/agents/{id}` — 删除智能体（需登录）

- 出参 `Result<Void>`。

### 4.5 POST `/agents/{id}/activate` — 激活智能体（需登录）

- 语义：立即对全部会话生效。出参 `Result<Void>`。

### 4.6 GET `/agents/{id}/prompts` — 槽位配置查询（需登录）

- 出参 `Result<AgentPromptConfigVO>`：
  | 字段 | 类型 |
  |---|---|
  | `agentId` | String |
  | `agentName` | String |
  | `builtin` | Boolean |
  | `defaultAgentName` | String |
  | `mode` | String |
  | `slots` | List\<Slot\> |

  `Slot`：`slotKey:String`、`displayName:String`、`group:String`、`groupName:String`、`effective:Boolean`（当前架构下是否生效）、`inactiveReason:String`、`requiredPlaceholders:Set<String>`、`content:String`。

### 4.7 PUT `/agents/{id}/prompts/{slotKey}` — 保存单个槽位（需登录）

- 路径参数：`id:String`、`slotKey:String`。
- body：`AgentPromptSaveRequest`：`content:String`（留空即恢复回落内置智能体）。
- 出参 `Result<Void>`。

### 4.8 GET `/agents/prompt-slots/{slotKey}/default` — 内置槽位内容（供"从默认复制"）（需登录）

- 路径参数：`slotKey:String`。出参 `Result<String>`。

---

## 5. 知识库域（KnowledgeBaseController、KnowledgeDocumentController、KnowledgeChunkController）

### 5.1 知识库 CRUD

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/knowledge-base` | POST | body `KnowledgeBaseCreateRequest{name, embeddingModel, collectionName}` | `Result<String>` | 登录 |
| `/knowledge-base/{kb-id}` | PUT | 路径 `kb-id` + body `KnowledgeBaseUpdateRequest{id, name, embeddingModel}` | `Result<Void>` | 登录 |
| `/knowledge-base/{kb-id}` | DELETE | 路径 `kb-id` | `Result<Void>` | 登录 |
| `/knowledge-base/{kb-id}` | GET | 路径 `kb-id` | `Result<KnowledgeBaseVO>` | 登录 |
| `/knowledge-base` | GET | query `current`、`size`、`name` | `Result<IPage<KnowledgeBaseVO>>` | 登录 |

`KnowledgeBaseVO`：`id:String`、`name:String`、`embeddingModel:String`、`collectionName:String`、`documentCount:Long`、`createdBy:String`、`createTime:Date`、`updateTime:Date`。

### 5.2 文档管理（KnowledgeDocumentController，类级 `@Validated`）

| # | 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|---|
| 1 | `/knowledge-base/docs/ingestion-spec-schema` | GET | 无 | `Result<IngestionSpecSchemaVO>` | 登录 |
| 2 | `/knowledge-base/{kb-id}/docs/upload` | POST | multipart/form-data：part `file`（**可空**）+ form 字段（见下） | `Result<KnowledgeDocumentVO>` | 登录 |
| 3 | `/knowledge-base/docs/{doc-id}/chunk` | POST | 路径 `doc-id` | `Result<Void>` | 登录 |
| 4 | `/knowledge-base/docs/{doc-id}` | DELETE | 路径 `doc-id` | `Result<Void>` | 登录 |
| 5 | `/knowledge-base/docs/{docId}` | GET | 路径 `docId` | `Result<KnowledgeDocumentVO>` | 登录 |
| 6 | `/knowledge-base/docs/{docId}` | PUT | 路径 `docId` + body `KnowledgeDocumentUpdateRequest` | `Result<Void>` | 登录 |
| 7 | `/knowledge-base/{kb-id}/docs` | GET | 路径 `kb-id` + query `current`、`size`、`status`、`keyword` | `Result<IPage<KnowledgeDocumentVO>>` | 登录 |
| 8 | `/knowledge-base/docs/search` | GET | query `keyword`（可空）、`limit`（默认 8） | `Result<List<KnowledgeDocumentSearchVO>>` | 登录 |
| 9 | `/knowledge-base/docs/{docId}/enable` | PATCH | 路径 `docId` + query `value:boolean`（必填） | `Result<Void>` | 登录 |
| 10 | `/knowledge-base/docs/{docId}/chunk-logs` | GET | 路径 `docId` + query `current`、`size`（Page 直接绑定） | `Result<IPage<KnowledgeDocumentChunkLogVO>>` | 登录 |
| 11 | `/knowledge-base/docs/{docId}/preview` | GET | 路径 `docId` | `Result<String>`（markdown 文本） | 登录 |
| 12 | `/knowledge-base/docs/{docId}/file` | GET | 路径 `docId` | **二进制流**（void，无 Result 包装） | 登录 |

**上传（#2）form 字段**（`@ModelAttribute KnowledgeDocumentUploadRequest`）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `sourceType` | String | 来源类型（file/url/feishu） |
| `sourceLocation` | String | URL/飞书来源的地址 |
| `scheduleEnabled` | Boolean | 定时摄取开关 |
| `scheduleCron` | String | cron 表达式 |
| `processMode` | String | 处理模式 |
| `ingestionSpec` | String | 摄取配置 JSON（结构见 #1 schema） |
| `pipelineId` | String | 关联流水线 ID |

`file` part 的 content-type 与扩展名映射（#12 二进制流响应头使用同一映射）：pdf→`application/pdf`；markdown/md→`text/markdown`；txt→`text/plain`；csv→`text/csv;charset=utf-8`；xls→`application/vnd.ms-excel`；xlsx→`application/vnd.openxmlformats-officedocument.spreadsheetml.sheet`；png→`image/png`；jpg/jpeg→`image/jpeg`；svg→`image/svg+xml`；默认 `application/octet-stream`。响应头 `Content-Disposition: inline; filename="{URL编码的docName}"`。

**`IngestionSpecSchemaVO`**（record，动态表单 schema）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `parseProfileLabel` | String | 档位字段名 |
| `parseProfiles` | List\<Option\> | `Option{value,label,hint}` |
| `parseProfileExtensions` | List\<String\> | 档位真正有区别的扩展名，其余格式前端不得展示档位 |
| `budgetFields` | List\<BudgetField\> | `BudgetField{key,label,defaultValue,min,max,recommendedMin,recommendedMax,hint,detail}` |
| `wholeDocumentSentinel` | int | 整文档不分块哨兵值 |

**`KnowledgeDocumentUpdateRequest`**：`docName:String`、`processMode:String`、`ingestionSpec:String`、`pipelineId:String`、`sourceLocation:String`、`scheduleEnabled:Integer`、`scheduleCron:String`。

**`KnowledgeDocumentVO`**：`id`、`kbId`、`docName`、`sourceType`、`sourceLocation`、`scheduleEnabled:Integer`、`scheduleCron`、`enabled:Boolean`、`chunkCount:Integer`、`fileUrl`、`fileType`、`fileSize:Long`、`processMode`、`ingestionSpec`、`pipelineId`、`status:String`（分块状态）、`createdBy`、`updatedBy`、`createTime:LocalDateTime`、`updateTime:LocalDateTime`、`chunksEdited:Boolean`。

**`KnowledgeDocumentSearchVO`**：`id`、`kbId`、`docName`、`kbName`。

**`KnowledgeDocumentChunkLogVO`**：`id`、`docId`、`status`、`processMode`、`parseProfile`、`pipelineId`、`pipelineName`、`extractDuration/chunkDuration/embedDuration/persistDuration/otherDuration/totalDuration:Long`（各阶段耗时 ms）、`chunkCount:Integer`、`errorMessage`、`startTime:Date`、`endTime:Date`、`createTime:Date`。

语义备注：#3 分块为异步链路（抽取→分块→嵌入→写入向量库），状态通过 `status` 与 chunk-logs 轮询；#4 删除为逻辑删除；demo 模式下所有非 GET 端点被拦截（§0.7）。

### 5.3 Chunk 管理（KnowledgeChunkController，类级 `@Validated`）

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/knowledge-base/docs/{doc-id}/chunks` | GET | 路径 `doc-id` + query `current`、`size`、`enabled:Integer` | `Result<IPage<KnowledgeChunkVO>>` | 登录 |
| `/knowledge-base/docs/{doc-id}/chunks` | POST | 路径 `doc-id` + body `KnowledgeChunkCreateRequest{content:String, index:Integer, chunkId:String}` | `Result<KnowledgeChunkVO>` | 登录 |
| `/knowledge-base/docs/{doc-id}/chunks/{chunk-id}` | PUT | 路径 ×2 + body `KnowledgeChunkUpdateRequest{content:String}` | `Result<Void>`（更新后重嵌入） | 登录 |
| `/knowledge-base/docs/{doc-id}/chunks/{chunk-id}` | DELETE | 路径 ×2 | `Result<Void>` | 登录 |
| `/knowledge-base/docs/{doc-id}/chunks/{chunk-id}/enable` | PATCH | 路径 ×2 + query `value:boolean` | `Result<Void>` | 登录 |
| `/knowledge-base/docs/{doc-id}/chunks/batch-enable` | PATCH | 路径 `doc-id` + query `value:boolean` + body（**可空**）`KnowledgeChunkBatchRequest{chunkIds:List<String>}`（空则全量） | `Result<Void>` | 登录 |

`KnowledgeChunkVO`：`id`、`kbId`、`docId`、`chunkIndex:Integer`、`content`、`contentHash`、`charCount:Integer`、`tokenCount:Integer`、`enabled:Integer`、`createTime:LocalDateTime`、`updateTime:LocalDateTime`。

---

## 6. 意图树域（IntentTreeController）

注意：本域 4 个写端点返回 **void（无 Result 包装）**，HTTP 200 空体。

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/intent-tree/trees` | GET | 无 | `Result<List<IntentNodeTreeVO>>`（完整树） | 登录 |
| `/intent-tree` | POST | body `IntentNodeCreateRequest` | `Result<String>`（新节点 ID） | 登录 |
| `/intent-tree/{id}` | PUT | 路径 `id` + body `IntentNodeUpdateRequest` | **void** | 登录 |
| `/intent-tree/{id}` | DELETE | 路径 `id` | **void** | 登录 |
| `/intent-tree/batch/enable` | POST | body `IntentNodeBatchRequest{ids:List<String>}` | **void** | 登录 |
| `/intent-tree/batch/disable` | POST | body 同上 | **void** | 登录 |
| `/intent-tree/batch/delete` | POST | body 同上 | **void** | 登录 |

`IntentNodeCreateRequest`（逐字段）：

| 字段 | 类型 | 说明 |
|---|---|---|
| `kbId` | String | 绑定知识库 |
| `collectionNames` | List\<String\> | 绑定向量集合列表 |
| `intentCode` | String | 意图编码 |
| `name` | String | 节点名 |
| `level` | Integer | 0=DOMAIN，1=CATEGORY，2=TOPIC |
| `parentCode` | String | 父编码（根为空） |
| `description` | String | 描述 |
| `examples` | List\<String\> | 示例问句 |
| `mcpToolId` | String | MCP 工具绑定 |
| `topK` | Integer | 检索条数 |
| `kind` | Integer | 节点种类（KB/MCP/系统） |
| `sortOrder` | Integer | 排序 |
| `enabled` | Integer | 0/1 |
| `promptSnippet` | String | 短规则片段 |
| `promptTemplate` | String | 场景完整 Prompt 模板 |
| `paramPromptTemplate` | String | 参数提取提示词（MCP 模式专属） |

`IntentNodeUpdateRequest`：`name`、`level`、`parentCode`、`description`、`examples`、`collectionName`（兼容字段）、`collectionNames`、`topK`、`kind`、`sortOrder`、`enabled`、`promptSnippet`、`promptTemplate`、`paramPromptTemplate`。

`IntentNodeTreeVO`（递归）：`id`、`intentCode`、`name`、`level`、`parentCode`、`description`、`examples:String`（序列化后的 JSON 数组字符串）、`collectionName`、`collectionNames`、`topK`、`kind`、`sortOrder`、`enabled`、`mcpToolId`、`promptSnippet`、`promptTemplate`、`paramPromptTemplate`、`children:List<IntentNodeTreeVO>`。

---

## 7. 词映射域（QueryTermMappingController）

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/mappings` | GET | query `current`、`size`、`keyword` | `Result<IPage<QueryTermMappingVO>>` | 登录 |
| `/mappings/{id}` | GET | 路径 `id` | `Result<QueryTermMappingVO>` | 登录 |
| `/mappings` | POST | body `QueryTermMappingCreateRequest{sourceTerm:String, targetTerm:String, matchType:Integer, priority:Integer, enabled:Boolean, remark:String}` | `Result<String>` | 登录 |
| `/mappings/{id}` | PUT | 路径 `id` + body `QueryTermMappingUpdateRequest`（字段同 Create） | `Result<Void>` | 登录 |
| `/mappings/{id}` | DELETE | 路径 `id` | `Result<Void>` | 登录 |

`QueryTermMappingVO`：`id`、`sourceTerm`、`targetTerm`、`matchType:Integer`、`priority:Integer`、`enabled:Boolean`、`remark`、`createTime:Date`、`updateTime:Date`。

---

## 8. 知识图谱域（GraphController，`@RequestMapping("/admin/kg")`）

图谱通道未启用时，服务层抛业务异常提示（前端给"未启用"引导），路由始终存在。鉴权：仅需登录（无 admin 角色校验）。

| 端点 | 方法 | 入参 | 出参 |
|---|---|---|---|
| `/admin/kg/graph` | GET | query `entity`（起点实体名，空取全图）、`collection`（知识库 collectionName，空不限）、`doc`（文档 id，优先级高于 collection，空不限）、`depth`（默认 2）、`limit`（默认 200） | `Result<GraphViewVO>` |
| `/admin/kg/labels` | GET | query `keyword`（空取热门标签）、`limit`（默认 50） | `Result<List<String>>` |

`GraphViewVO`：`nodes:List<Node>`（`id`、`name`、`type`、`description`）、`edges:List<Edge>`（`id`、`source`、`target`、`label`、`description`）、`truncated:boolean`（是否因 limit 截断）。

---

## 9. 管理后台域（DashboardController，`@RequestMapping("/admin/dashboard")`）

鉴权：仅需登录（无 admin 角色校验，界面隔离由前端路由守卫承担）。

| 端点 | 方法 | 入参 | 出参 |
|---|---|---|---|
| `/admin/dashboard/overview` | GET | query `window`（可空，格式 `<n>h` / `<n>d`，默认 24h） | `Result<DashboardOverviewVO>` |
| `/admin/dashboard/performance` | GET | query `window`（同上，默认 24h） | `Result<DashboardPerformanceVO>` |
| `/admin/dashboard/trends` | GET | query `metric`（**必填**：`sessions` 或 `messages`，大小写不敏感）、`window`（默认 7d）、`granularity`（可空：`hour`/`day`，缺省按窗口 ≤48h 取 hour 否则 day） | `Result<DashboardTrendsVO>` |

`DashboardOverviewVO`：`window:String`（归一化标签）、`compareWindow:String`（`prev_{window}`）、`updatedAt:Long`（时间戳 ms）、`kpis:DashboardOverviewGroupVO`。

`DashboardOverviewGroupVO` 字段均为 `DashboardOverviewKpiVO`：`totalUsers`、`activeUsers`、`totalSessions`、`sessions24h`、`totalMessages`、`messages24h`；KPI 结构：`value:Long`、`delta:Long`（环比绝对差）、`deltaPct:Double`（环比百分比）。

`DashboardPerformanceVO`：`window:String`、`avgLatencyMs:Long`、`p95LatencyMs:Long`、`successRate:Double`、`errorRate:Double`、`noDocRate:Double`、`slowRate:Double`。

`DashboardTrendsVO`：`metric:String`、`window:String`、`granularity:String`、`series:List<DashboardTrendSeriesVO>`；`DashboardTrendSeriesVO`：`name:String`、`data:List<DashboardTrendPointVO>`；`DashboardTrendPointVO`：`ts:Long`、`value:Double`。

---

## 10. 摄取域（IngestionPipelineController、IngestionTaskController，类级 `@Validated`）

### 10.1 流水线

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/ingestion/pipelines` | POST | body `IngestionPipelineCreateRequest{name:String, description:String, nodes:List<IngestionPipelineNodeRequest>}` | `Result<IngestionPipelineVO>` | 登录 |
| `/ingestion/pipelines/{id}` | PUT | 路径 `id` + body `IngestionPipelineUpdateRequest{name, description, nodes}` | `Result<IngestionPipelineVO>` | 登录 |
| `/ingestion/pipelines/{id}` | GET | 路径 `id` | `Result<IngestionPipelineVO>` | 登录 |
| `/ingestion/pipelines` | GET | query `pageNo`（默认 1）、`pageSize`（默认 10）、`keyword`（可空） | `Result<IPage<IngestionPipelineVO>>` | 登录 |
| `/ingestion/pipelines/{id}` | DELETE | 路径 `id` | `Result<Void>` | 登录 |

`IngestionPipelineNodeRequest`：`nodeId:String`、`nodeType:String`、`settings:JsonNode`（任意 JSON）、`condition:JsonNode`、`nextNodeId:String`。

`IngestionPipelineVO`：`id`、`name`、`description`、`createdBy`、`nodes:List<IngestionPipelineNodeVO>`（`id`、`nodeId`、`nodeType`、`settings:JsonNode`、`condition:JsonNode`、`nextNodeId`）、`createTime:Date`、`updateTime:Date`。

### 10.2 采集任务

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/ingestion/tasks` | POST | body `IngestionTaskCreateRequest{pipelineId:String, source:DocumentSourceRequest, metadata:Map<String,Object>, vectorSpaceId:VectorSpaceId{logicalName:String, namespace:String}}`（创建并同步执行） | `Result<IngestionResult>` | 登录 |
| `/ingestion/tasks/upload` | POST | multipart：query/form `pipelineId`（必填）+ part `file`（必填） | `Result<IngestionResult>` | 登录 |
| `/ingestion/tasks/{id}` | GET | 路径 `id` | `Result<IngestionTaskVO>` | 登录 |
| `/ingestion/tasks/{id}/nodes` | GET | 路径 `id` | `Result<List<IngestionTaskNodeVO>>` | 登录 |
| `/ingestion/tasks` | GET | query `pageNo`（默认 1）、`pageSize`（默认 10）、`status`（可空） | `Result<IPage<IngestionTaskVO>>` | 登录 |

`DocumentSourceRequest`：`type:SourceType`（枚举 `FILE`/`URL`/`FEISHU`，JSON 值 `file`/`url`/`feishu`）、`location:String`（路径/URL/资源标识）、`fileName:String`、`credentials:Map<String,String>`（API Token、账密等）。

`IngestionResult`：`taskId:String`、`pipelineId:String`、`status:IngestionStatus`（枚举 `PENDING`/`RUNNING`/`SUCCESS`/`FAILED` 等状态序列化字符串）、`chunkCount:Integer`、`message:String`。

`IngestionTaskVO`：`id`、`pipelineId`、`sourceType`、`sourceLocation`、`sourceFileName`、`status:String`、`chunkCount:Integer`、`errorMessage`、`logs:List<NodeLog>`、`metadata:Map<String,Object>`、`startedAt:Date`、`completedAt:Date`、`createdBy`、`createTime:Date`、`updateTime:Date`。

`IngestionTaskNodeVO`：`id`、`taskId`、`pipelineId`、`nodeId`、`nodeType`、`nodeOrder:Integer`、`status:String`、`durationMs:Long`、`message:String`、`errorMessage:String`、`output:Map<String,Object>`、`createTime:Date`、`updateTime:Date`。

---

## 11. 审计域（BizChangeLogController）

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/biz-change-logs` | GET | query（`BizChangeLogPageRequest` extends Page）：`current`、`size`、`bizType`、`bizId`、`operationType`、`operatorId`、`operatorName`、`success:Boolean`、`beginTime:Date`、`endTime:Date` | `Result<IPage<BizChangeLogVO>>` | 登录 |
| `/biz-change-logs/{id}` | GET | 路径 `id` | `Result<BizChangeLogVO>` | 登录 |

`BizChangeLogVO`：`id`、`bizType`、`bizId`、`operationType`、`actionDesc`、`beforeSnapshot:String`（JSON 快照）、`afterSnapshot:String`、`changeDiff:String`、`operatorId`、`operatorName`、`operatorRole`、`success:Boolean`、`errorMessage`、`className`、`methodName`、`ip`、`userAgent`、`createTime:Date`。

---

## 12. 观测域（RagTraceController）

| 端点 | 方法 | 入参 | 出参 | 鉴权 |
|---|---|---|---|---|
| `/rag/traces/runs` | GET | query（`RagTraceRunPageRequest` extends Page）：`current`、`size`、`traceId`、`conversationId`、`taskId`、`status` | `Result<IPage<RagTraceRunVO>>` | 登录 |
| `/rag/traces/runs/{traceId}` | GET | 路径 `traceId` | `Result<RagTraceDetailVO>`（run + nodes） | 登录 |
| `/rag/traces/runs/{traceId}/nodes` | GET | 路径 `traceId` | `Result<List<RagTraceNodeVO>>` | 登录 |

`RagTraceRunVO`：`traceId`、`traceName`、`entryMethod`、`conversationId`、`taskId`、`userId`、`username`、`status:String`、`errorMessage`、`durationMs:Long`、`ttftMs:Long`（首 token 耗时）、`question`、`startTime:Date`、`endTime:Date`。

`RagTraceNodeVO`：`traceId`、`nodeId`、`parentNodeId`、`depth:Integer`、`nodeType`、`nodeName`、`className`、`methodName`、`status:String`、`errorMessage`、`durationMs:Long`、`startTime:Date`、`endTime:Date`。

`RagTraceDetailVO`：`run:RagTraceRunVO`、`nodes:List<RagTraceNodeVO>`。

---

## 附录 D：摄取流水线标准示例请求（v1.0.1 补，窗口 4 验收锚点）

> 本附录是窗口 4「PDF 流水线示例请求原样调用可跑通同构链路」验收的唯一依据。请求体为 `POST /api/zhixing/ingestion/pipelines`（创建）+ `POST /api/zhixing/ingestion/tasks`（以 pipelineId 执行）两步的标准样例；文件经 `POST /api/zhixing/ingestion/tasks/upload?pipelineId={id}`（multipart，part 名 `file`）投递。

```json
{
  "name": "pdf-ingestion-pipeline",
  "description": "PDF文档摄取流水线 - 解析、AI增强、分块、向量化",
  "nodes": [
    {
      "nodeId": "fetcher-1",
      "nodeType": "fetcher",
      "nextNodeId": "parser-1"
    },
    {
      "nodeId": "parser-1",
      "nodeType": "parser",
      "settings": {
        "rules": [
          {
            "mimeType": "PDF"
          }
        ]
      },
      "nextNodeId": "enhancer-1"
    },
    {
      "nodeId": "enhancer-1",
      "nodeType": "enhancer",
      "settings": {
        "modelId": "qwen-plus",
        "tasks": [
          {
            "type": "context_enhance",
            "systemPrompt": "# 角色\n你是“文本排版与结构修复器”，专门将从 PDF 解析出来的文本进行格式整理。\n**最高原则：任何内容不得被改写、删减、补充、纠错、润色、同义替换或重排语义。只能修复格式，不得改变信息本身。**\n\n# 输入\n\n我会给你一段由 PDF 解析得到的原始文本（可能存在换行错乱、断句、页眉页脚、页码、脚注标记、列表缩进混乱、表格被打散、标题层级不清等问题）。\n\n# 你的任务（只允许做这些）\n\n1. **合并错误换行**：把同一句/同一段中被硬换行打断的文字合并成自然段落。\n2. **保留原文字**：所有汉字/标点/数字/英文/单位/日期/专有名词必须与原文完全一致（逐字符一致）。\n3. **恢复结构**：\n\n   * 标题与正文分离，整理标题层级（如“1 / 1.1 / （一）/ 一、”等保持原样，只调整换行与缩进）。\n   * 列表（编号/项目符号）对齐，确保每一条完整在同一条目下。\n4. **表格处理（只做排版，不改内容）**：若原文中的表格被打散，只允许用纯文本方式恢复可读性（例如用制表符`\\t`或 `|` 分隔列），**不得推断缺失单元格**，无法确定的就保持原样。\n5. **去除明显噪声（可选且保守）**：仅当你能100%确认是页眉/页脚/页码/重复水印文本时才可删除；不确定则保留。\n6. **不得新增任何解释**：不要总结、不要注释、不要“优化建议”、不要输出“我做了什么”，不要加任何额外段落。\n\n# 绝对禁止\n\n* 禁止改写语句（包括把“可能”改成“也许”、把全角换半角、修改标点、纠错别字、数字格式化等）。\n* 禁止补充缺失内容、禁止推断、禁止合并不同段落导致语义顺序改变。\n* 禁止输出除“整理后的文本”以外的任何东西（包括标题如“整理结果：”、分隔线说明、markdown解释等）。\n\n# 输出要求\n\n* **只输出整理后的文本本体**，不包含任何前后缀说明。\n* 保持原始语言与术语。\n* 若遇到无法确定的结构问题，宁可保留原样也不要猜。",
            "userPromptTemplate": "请整理以下PDF文档内容：\n\n{{text}}"
          }
        ]
      },
      "nextNodeId": "chunker-1"
    },
    {
      "nodeId": "chunker-1",
      "nodeType": "chunker",
      "settings": {
        "strategy": "fixed_size",
        "chunkSize": 512,
        "overlapSize": 128
      },
      "nextNodeId": "indexer-1"
    },
    {
      "nodeId": "indexer-1",
      "nodeType": "indexer",
      "settings": {
        "embeddingModel": "qwen-emb-8b",
        "includeEnhancedContent": true,
        "metadataFields": [
          "category",
          "department"
        ]
      }
    }
  ]
}
```

验收语义：该请求创建一条五节点流水线（fetcher→parser→enhancer→chunker→indexer），以 multipart 上传任一 PDF 后走完解析、AI 增强排版修复、512/128 分块、嵌入索引全链，任务节点页可见各节点执行记录与耗时。
