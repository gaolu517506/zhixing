# 知行 SSE 流式协议契约（sse-protocol · v1.0.1）

> 本契约为知行流式问答端点 `GET /api/zhixing/rag/v3/chat` 的事件协议冻结规格：请求定义、事件类型全集、载荷逐字段、事件顺序状态机、终态规则、前端消费约定。后端发送实现与前端解析实现均以本契约为准。
> 冻结依据：后端发送代码（SSEEventType 枚举 + 全部 sendEvent 调用点）为准、前端解析代码（useStreamResponse.ts + chatStore.ts）交叉验证。

## 1. 请求定义

- 端点：`GET /api/zhixing/rag/v3/chat`
- produces：`text/event-stream;charset=UTF-8`
- 鉴权：登录态；token 经 `Authorization` 请求头传递（裸值，无 Bearer 前缀；sa-token `token-name: Authorization`）。前端 fetch 显式携带 `Accept: text/event-stream` 与 `Authorization`。
- query 参数清单：

| 参数 | 必填 | 默认 | 说明 |
|---|---|---|---|
| `question` | 是 | — | 用户问题 |
| `conversationId` | 否 | 服务端生成雪花 ID | 续聊时传入 meta 返回的会话 ID；为空则新建会话（首条 user 消息落库触发会话创建与 LLM 标题生成） |
| `deepThinking` | 否 | `"false"` | `"true"` 开启深度思考通道；前端仅在开关打开时才附加该参数 |

- 幂等：`@IdempotentSubmit(key="T(com.zhixing.framework.context.UserContext).getUserId()", message="当前会话处理中，请稍后再发起新的对话")`。同一用户在途对话未结束时再发起 → 抛 `ClientException`（码 A000001，message 如上）；该冲突发生在 SseEmitter 创建之前，以 JSON `Result` 响应（HTTP 200）。
- 超时：`SseEmitter(timeoutMs)`，取 `rag.default.sse-timeout-ms`（默认 300000 ms = 5 分钟）。超时后容器关闭连接（触发 `onTimeout`/`onError`，`SseEmitterSender` 置 closed，此后不再发送任何事件）。
- demo 模式：开启 `zhixing.demo-mode` 后该端点被拦截器直接以合成事件流响应（见 §6.5），不进入业务链路。
- 全局并发限流：`rag.rate-limit.global.enabled=true` 时进入分布式公平排队（`max-concurrent` 默认 10，`max-wait-seconds` 默认 15）；排队超时或线程池拒绝 → reject 事件流（见 §6.4）。

## 2. 事件类型全集（以后端发送代码为准、前端解析交叉验证）

后端事件枚举 `com.zhixing.rag.enums.SSEEventType` 与 `SseEmitterSender.sendEvent(name, data)` 的实际发送点全集：

| 事件名 | 发送方 | data 形态 | 语义 |
|---|---|---|---|
| `meta` | StreamChatEventHandler 构造；ChatQueueLimiter（reject 流程） | JSON 对象 `MetaPayload` | 会话与任务元信息，流的首个事件 |
| `message` | StreamChatEventHandler（onThinking/onContent 分片） | JSON 对象 `MessageDelta` | 增量内容（think/response 两型） |
| `finish` | StreamChatEventHandler.onComplete；ChatQueueLimiter（reject 流程） | JSON 对象 `CompletionPayload` | 回答完成（含落库后的 messageId、标题、来源、状态） |
| `cancel` | StreamTaskManager 取消回调 | JSON 对象 `CompletionPayload` | 用户主动停止 |
| `reject` | ChatQueueLimiter（限流拒绝）；DemoModeInterceptor（demo 拦截） | JSON 对象 `MessageDelta` | 拒绝说明文本 |
| `done` | 全部终态路径 | 字符串 `"[DONE]"`（序列化后为 `data: "[DONE]"`，带 JSON 引号） | 终态标记，总是最后一个事件 |

前端解析器（`useStreamResponse.ts`）的 switch 分支还注册了 `title` 与 `error` 两个事件名——**后端当前从不发送这两个命名事件**（全仓 grep 验证：sendEvent 只有 meta/message/finish/done/cancel/reject 六种；标题经 `finish`/`cancel` 载荷的 `title` 字段下发）。施工时可作为保留兼容分支实现，但知行后端无需发送。

## 3. 事件 data 载荷逐字段定义

### 3.1 `meta` — `com.zhixing.rag.dto.MetaPayload`

| 字段 | 类型 | 示例 |
|---|---|---|
| `conversationId` | String | `"1934615987534811136"` |
| `taskId` | String | `"1934615987981234176"` |

前端 TypeScript 侧 `StreamMetaPayload { conversationId: string; taskId: string }`。前端收到 meta 后：将 `conversationId` 设为当前会话（新会话在此刻"诞生"）、保存 `taskId` 供停止按钮使用；若用户在 meta 到达前已点停止（cancelRequested），立即对 taskId 补发 stop 请求。

### 3.2 `message` — `com.zhixing.rag.dto.MessageDelta`

| 字段 | 类型 | 示例 |
|---|---|---|
| `type` | String | `"think"` 或 `"response"` |
| `delta` | String | `" 本文介绍"`（增量片段） |

前端 `MessageDeltaPayload { type: string; delta: string }`。

**分片规则（增量格式，重要）**：
- 深度思考内容走 `type:"think"`（`onThinking` 回调），正文走 `type:"response"`（`onContent` 回调）。
- 每个回调收到的 chunk 按**码点安全**方式再切分为 ≤ `messageChunkSize` 个 Unicode 码点的片段，逐片独立发送 message 事件（避免多字节字符被截断）；配置键 `ai.stream.message-chunk-size`（v1.0.1 实证仲裁：config.md §5.3 为权威出处，yaml 契约值 **1**；实现代码在未配置时兜底 5，取值下限 1——两处默认值不同是契约现实，实现以 config 键为准）。
- 前端消费：`type==="think"` 追加到思考区并开始计时（thinkingStartAt）；`type==="response"` 追加到正文并终止思考计时（思考时长前端本地计算，服务端另行持久化计算值）。同一事件在 onMessage 与 onThinking 双通道都会进入（think 型先 onThinking 后 onMessage），store 内以 type 过滤防重复。

### 3.3 `finish` / `cancel` — `com.zhixing.rag.dto.CompletionPayload`

`@JsonInclude(NON_NULL)`（null 字段不输出）：

| 字段 | 类型 | 示例 | 说明 |
|---|---|---|---|
| `messageId` | String（可 null） | `"1934615990123456789"` | 落库后的 assistant 消息 ID；**字符串化避免前端 Number 精度丢失**；空回答/取消且无内容时为 null |
| `title` | String（可 null） | `"员工请假政策"` | 仅新会话或会话标题为空时下发；LLM 生成标题或回落 `"新对话"`；已命名会话为 null |
| `sources` | List\<SourceRef\>（可 null） | 见 endpoints.md §0.11 | 仅命中知识库时携带，与落库内容一致 |
| `messageStatus` | String 枚举 | `"NORMAL"` / `"INTERRUPTED"` / `"REJECTED"` | finish 路径为 NORMAL；cancel 路径为 INTERRUPTED；reject 路径为 REJECTED |

前端 `CompletionPayload { messageId?: string|null; title?: string|null; sources?: SourceRef[]; messageStatus?: PersistedMessageStatus }`。

### 3.4 `reject` — `MessageDelta`（type 固定 `"response"`）

| 字段 | 类型 | 示例 |
|---|---|---|
| `type` | String | `"response"` |
| `delta` | String | `"系统繁忙，请稍后再试"`（限流拒绝）或 `"体验环境仅支持查询操作"`（demo 拒绝） |

前端 onReject 直接把 delta 追加进正文区（与 response 增量同等渲染）。

### 3.5 `done`

data 为 JSON 字符串 `"[DONE]"`（线上报文 `data: "[DONE]"`）。前端 onDone 忽略载荷，仅作终态清理（isStreaming=false、清 taskId/abort 引用/streamingMessageId/cancelRequested）。

## 4. 事件顺序规则（状态机）

### 4.1 正常回答流（含深度思考）

```
meta → (message{type:"think"})* → (message{type:"response"})* → finish{messageStatus:"NORMAL"} → done
```

- meta 严格首个（在 handler 构造时即发，早于限流排队与流水线执行）。
- think 与 response 分段可交错出现（模型先思考后作答时为 think 段 → response 段；仅普通回答时只有 response 段）。
- answer/思考为空的 chunk（blank）不发送；`sources` 非空时暂存并于 finish 一并下发（不单独发事件）。
- finish 落库（含 thinkingContent/thinkingDuration/sources/retrievedChunks/replyToMessageId，messageStatus=NORMAL）先于事件发送；落库失败仅记日志，事件照发（messageId 为 null）。
- done 之后 `emitter.complete()`，流关闭；后续到达的任何回调因任务注销/连接关闭标志而忽略。

### 4.2 引导/空检索分支（正常流的变体）

意图引导（歧义澄清）或系统直答或"未检索到相关文档"时，跳过检索/模型流，直接产出 response 型 message（仍分片）→ finish → done。事件序列与 4.1 同构。

### 4.3 用户取消流

触发：`POST /api/zhixing/rag/v3/stop?taskId=...` → Redis 标记（`zhixing:stream:cancel:{taskId}`，TTL 30 分钟）+ topic `zhixing:stream:cancel` 广播（本节点经监听器统一处理，避免重复）。

```
meta → (message)* [截断] → cancel{messageStatus:"INTERRUPTED", messageId?, title?, sources?} → done
```

- 取消后到达的 onContent/onThinking/onSources/onGroundingChunks/onComplete 全部因 `isCancelled` 守卫丢弃（不会再有 message/finish）。
- 取消时若已累积正文则先落库（messageStatus=INTERRUPTED），cancel 载荷携带该 messageId；无内容则 messageId=null。
- cancel 后必发 done，然后 `emitter.complete()`。
- 前端 onCancel：正文追加后缀 `"\n\n（已停止生成）"`、消息状态置 cancelled、以 cancel.messageId 替换本地临时 ID、恢复会话标题。
- 若停止请求先于 meta 到达（前端 cancelRequested 标记），meta 到达时前端补发 stop，流以 4.3 语义收尾。

### 4.4 限流拒绝流（全局并发排队超时 / 线程池拒绝）

```
meta(业务 handler 构造时已发过一次) → meta{新 conversationId?, 新 taskId} → reject{delta:"系统繁忙，请稍后再试"} → finish{messageStatus:"REJECTED", messageId, title?} → done
```

- 注意：入队前业务 handler 已经发过一次 meta（原 conversationId/taskId）；拒绝路径会**再发一次 meta**（若请求未带 conversationId 会生成新的雪花会话 ID 与新 taskId），前端以最后一次 meta 为准覆盖 currentSessionId/streamTaskId——这是协议现实，知行按此实现。
- 拒绝前服务端会记录两条消息：user 原问题 + assistant 拒绝文本（status=REJECTED），finish 携带该 assistant 消息 messageId 与会话标题（新会话回查 LLM 标题，为空回落问题前 30 字截断）。
- 记录失败不阻塞 emitter：即使记录异常也保证 reject/finish/done 发出，前端一定能收到终态。
- 限流关闭（`enabled=false`）时直通执行，仅线程池拒绝才走 reject 流。

### 4.5 demo 模式拒绝流（拦截器合成，不进入业务）

```
reject{delta:"体验环境仅支持查询操作"} → done
```

拦截器直写：HTTP 200、`text/event-stream;charset=UTF-8`、无 meta、无 finish。前端 onReject 渲染文本、onDone 收尾。

### 4.6 服务端错误流

流水线执行异常 → `StreamCallback.onError` → `SseEmitterSender.fail(t)` → `emitter.completeWithError`（**不发送 error 命名事件**，连接异常关闭）。前端读取器读到流中断抛错 → 走重试逻辑（见 §7）。error 事件名仅作为前端保留分支：若收到，按 `payload.error` 或字符串化 payload 构造 Error。

## 5. 终态规则汇总

| 终态 | 事件序列尾部 | 流关闭方式 |
|---|---|---|
| 正常完成 | `finish(NORMAL)` → `done` | `emitter.complete()` |
| 用户取消 | `cancel(INTERRUPTED)` → `done` | `emitter.complete()` |
| 限流拒绝 | `finish(REJECTED)` → `done` | `emitter.complete()` |
| demo 拒绝 | `done`（无 finish） | 拦截器 flush 后响应结束 |
| 服务端错误 | 无（连接异常断开） | `emitter.completeWithError(t)` |
| SSE 超时（5 分钟） | 无 | 容器关闭，`onTimeout` 置位 |

核心不变式：**凡业务路径（完成/取消/拒绝/demo）必以 `done` 结尾**；前端所有流式状态清理锚定 onDone / onError / fetch 结束三个入口。

## 6. 前端消费约定（`useStreamResponse.ts` + `chatStore.ts` 双向核对结论）

### 6.1 解析器

- `fetch` GET + `ReadableStream` 手动解析（不用 EventSource，因需携带 Authorization 头）。
- 行协议：`\r?\n` 分行；空行触发 dispatch；`:` 开头为注释行忽略；`event:` 设定事件名（默认 `"message"`）；`data:` 多行以 `\n` join 后尝试 `JSON.parse`（失败回落原始字符串）。
- AbortSignal 检查在每个 read 循环前；abort 时 `reader.cancel()` 并向上抛 AbortError。

### 6.2 重试

- `createStreamResponse({url, headers, retryCount, retryDelayMs}, handlers)`：默认 retryCount=2、retryDelayMs=600；chat 场景传 **retryCount: 1**（首次 + 1 次重试）。
- 触发条件：非 ok 响应（`SSE 请求失败（status）`）或网络/读流异常；**abort 引起的异常不重试**直接抛出。
- 退避：`600ms * 2^attempt`（600 → 1200 → ...）。
- 注意：重试会重新发起完整 GET（原 query 原样重发），服务端按新任务处理；幂等锁在首次请求 emitter 返回后已释放，不拦截重试。

### 6.3 AbortController

- `createStreamResponse` 内部创建 `AbortController`，`cancel()` 供中断 fetch；chat store 将其存为 `streamAbort`。
- 停止生成主路径是**服务端 stop**：`cancelGeneration()` 置 `cancelRequested=true` 并 `POST /rag/v3/stop?taskId={streamTaskId}`（taskId 来自 meta）；AbortController.abort 主要用于切换/新建会话时的本地断流。
- 发送前已 streaming 则拒绝重复发送。

### 6.4 处理器语义映射（store 行为）

| handler | 行为 |
|---|---|
| `onMeta` | currentSessionId ← payload.conversationId；streamTaskId ← payload.taskId；upsert 会话（标题暂用"新对话"）；若 cancelRequested 补发 stopTask |
| `onMessage` | 仅 type==="response" 时追加正文 |
| `onThinking` | 仅 type==="think" 时追加思考并启动计时 |
| `onReject` | delta 追加正文（渲染拒绝文案） |
| `onFinish` | 以 messageId 替换临时 ID、status=done、sources/messageStatus 落位、title 更新会话 |
| `onCancel` | 追加"（已停止生成）"后缀、status=cancelled |
| `onDone` | 清空全部流式中间态 |
| `onTitle` | 保留分支：更新会话标题（后端不发） |
| `onError` | status=error + toast；保留分支：后端不发送 error 命名事件，此分支主要承接解析器抛出的异常 |

## 7. 施工验收要点（知行按此对齐）

1. 六个事件名与载荷字段名必须与 §2/§3 逐字一致（前端契约是按字段名解构的）。
2. `done` 事件 data 必须是带引号的 JSON 字符串 `"[DONE]"`。
3. `messageId` 必须字符串化；`CompletionPayload`/`SourceRef` 必须 NON_NULL 序列化。
4. `meta` 必须是首个事件；`done` 必须是最后一个事件（demo 拒绝除外）。
5. 深度思考增量以 `type:"think"` 标记、正文以 `type:"response"`，同一 message 事件名下复用。
6. 取消路径必须 `cancel → done` 且无 finish；拒绝路径必须 `finish(REJECTED) → done`。
7. SSE 连接超时默认 300000ms，可经 `rag.default.sse-timeout-ms` 配置。
8. 同用户并发对话由幂等锁拦截，返回 JSON Result（A000001），流式协议内不再重复拒绝。
9. **模型切换无感语义**（官方课程文章）：首包探测阶段缓冲所有事件（ProbeBufferingCallback 装饰器），确保模型路由降级切换时用户端不会收到半截的脏数据——切换完成后一次性放出正确流。

> 状态：已冻结 v1.0。变更须经主控仲裁后更新版本号并广播全部轨道。
