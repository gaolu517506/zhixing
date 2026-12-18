# 知行配置契约（config · v1.0.3）

> 本契约为知行全部配置的冻结规格：application.yaml 逐 key（含默认值与注释语义）、环境变量清单、依赖坐标总表、各模块资源文件。装配实现以本契约为唯一依据，不得自行发明配置项。
> 品牌值说明：`rag.*` 键族属对外契约逐字保留；带品牌前缀的顶层开关段统一以 `zhixing` 为前缀段（键结构不变）；供应商清单基线 = 百炼 / SiliconFlow / DeepSeek / 智谱 四家（OpenAI 兼容协议）。

## 1. 服务端口、context-path、上传限制

```yaml
server:
  port: 9090
  servlet:
    context-path: /api/zhixing
```

- 主应用端口 9090；context-path `/api/zhixing`（前端 dev 代理将 `/api` 转发至 `http://localhost:9090`）
- SSE 全局超时：`rag.default.sse-timeout-ms: 300000`（毫秒，默认 5 分钟）
- 文件上传：`spring.servlet.multipart.max-file-size: 50MB`、`max-request-size: 100MB`
- 工具服务：`server.port: 9099`（无 context-path）；MCP 协议 Servlet 注册在 `/mcp`

## 2. 数据源（PostgreSQL + HikariCP）

```yaml
spring:
  datasource:
    driver-class-name: org.postgresql.Driver
    type: com.zaxxer.hikari.HikariDataSource
    username: postgres
    password: postgres
    url: jdbc:postgresql://127.0.0.1:5432/zhixing?client_encoding=UTF8
    hikari:
      connection-timeout: 5000        # 获取连接超时 ms
      idle-timeout: 600000            # 空闲回收 ms（10min）
      max-lifetime: 1800000           # 连接最大存活 ms（30min）
      maximum-pool-size: 10
      minimum-idle: 5
      pool-name: ZhixingHikariPool
```

默认库连接：`127.0.0.1:5432`，库 `zhixing`，账号/密码 `postgres/postgres`，强制 UTF8 编码。

## 3. Redis

```yaml
spring:
  data:
    redis:
      host: 127.0.0.1
      port: 6379
      password: 123456
```

密码默认值 `123456`。Redis 承载：Sa-Token 会话（sa-token-redis-template）、Redisson 分布式信号量/锁/公平限流队列（Lua：queue_claim_atomic.lua、snowflake_init.lua）、意图树/智能体提示词/查询词映射缓存。

## 4. RocketMQ

```yaml
rocketmq:
  name-server: 127.0.0.1:9876
  producer:
    group: zhixing-producer${unique-name:}_pg
    send-message-timeout: 2000
```

- NameServer 默认 `127.0.0.1:9876`；生产者组 `zhixing-producer${unique-name:}_pg`（`${unique-name:}` 为可选实例隔离后缀，默认空）；发送超时 2000ms
- 消费侧（事务消息半消息 + 回查）：knowledge 分块/清理、rag 消息反馈等 Consumer 与 TransactionChecker 成对出现；框架层 `RocketMQProducerAdapter/DelegatingTransactionListener/TransactionChecker` + `@IdempotentConsume` 幂等消费

## 5. `ai.*` 配置段（逐 key 全量）

### 5.1 ai.providers（四供应商，OpenAI 兼容端点）

```yaml
ai:
  providers:
    bailian:                                     # 阿里云百炼
      url: https://dashscope.aliyuncs.com
      api-key: ${BAILIAN_API_KEY:}
      endpoints:
        chat: /compatible-mode/v1/chat/completions
        embedding: /compatible-mode/v1/embeddings
        rerank: /api/v1/services/rerank/text-rerank/text-rerank
    siliconflow:                                 # SiliconFlow
      url: https://api.siliconflow.cn
      api-key: ${SILICONFLOW_API_KEY:}
      endpoints:
        chat: /v1/chat/completions
        embedding: /v1/embeddings
    deepseek:
      url: https://api.deepseek.com
      api-key: ${DEEPSEEK_API_KEY:}
      endpoints:
        chat: /chat/completions
    zhipu:
      url: https://open.bigmodel.cn
      api-key: ${ZHIPU_API_KEY:}
      endpoints:
        chat: /api/paas/v4/chat/completions
```

### 5.2 ai.selection（选型熔断）

```yaml
  selection:
    failure-threshold: 2        # 连续失败阈值，达到即熔断该候选
    open-duration-ms: 30000     # 熔断打开时长 ms（半开恢复见 RoutingLLMService）
```

### 5.3 ai.stream

```yaml
  stream:
    message-chunk-size: 1       # SSE 增量聚合粒度
```

### 5.4 ai.chat（候选模型与三档 tiers）

```yaml
  chat:
    candidates:                          # 全局候选池
      - id: qwen-plus
        provider: bailian
        model: qwen-plus-latest
      - id: qwen-flash
        provider: bailian
        model: qwen-flash
      - id: qwen4-max
        provider: bailian
        model: qwen4-max
        supports-thinking: true
      - id: glm-4.7
        provider: zhipu
        model: glm-4.7
        supports-thinking: true
      - id: deepseek-chat
        provider: deepseek
        model: deepseek-chat
      - id: deepseek-reasoner
        provider: deepseek
        model: deepseek-reasoner
        supports-thinking: true

    default-tier: standard               # 默认档位
    deep-thinking-tier: deep             # 深度思考档位

    tiers:                               # 三档：fast / standard / deep
      fast:
        candidates: [ qwen-flash, qwen-plus, deepseek-chat ]
        timeout-ms: 5000
      standard:
        candidates: [ qwen4-max, qwen-plus, deepseek-chat, glm-4.7 ]
        timeout-ms: 30000
      deep:
        candidates: [ qwen4-max, deepseek-reasoner, glm-4.7 ]
        timeout-ms: 120000
```

启动时由 `ChatTierConfigValidator` 校验（tier 候选必须存在于全局 candidates 等）。

### 5.5 ai.embedding（默认维度 1536、批量路由）

```yaml
  embedding:
    default-model: qwen-emb-8b
    candidates:
      - id: qwen-emb-8b
        provider: siliconflow
        model: Qwen/Qwen3-Embedding-8B
        dimension: ${rag.default.dimension}     # 引用 → 1536
        priority: 1
      - id: text-embedding-v4
        provider: bailian
        model: text-embedding-v4
        dimension: ${rag.default.dimension}     # 1536
        priority: 2
```

- **维度语义（v1.0.3 裁决）**：候选 `dimension` 既是 `RoutingEmbeddingService` 的输出维度断言值，也是嵌入请求参数——OpenAI 兼容嵌入请求体必须携带 `"dimensions": <candidate.dimension>`（MRL 降维）。SiliconFlow `Qwen/Qwen3-Embedding-8B` 不传 `dimensions` 默认返回 4096 维、百炼 `text-embedding-v4` 默认 1024 维，均与契约钉死 1536 冲突；客户端构造已收 `dimension`，请求体按正维度值补齐该字段。

### 5.6 ai.rerank

```yaml
  rerank:
    default-model: qwen3-rerank
    candidates:
      - id: qwen3-rerank
        provider: bailian
        model: qwen3-rerank
        priority: 1
      - id: rerank-noop          # 兜底空实现（provider: noop）
        provider: noop
        model: noop
        priority: 100
```

### 5.7 ai.vlm（图生文）

```yaml
  vlm:
    default-model: qwen-vl-max
    candidates:
      - id: qwen-vl-max
        provider: bailian
        model: qwen-vl-max
```

## 6. `rag.*` 配置段（逐 key 全量）

### 6.1 rag.storage（对象存储 S3/OSS）

```yaml
rag:
  storage:
    type: s3                     # 可选 s3（rustfs / minio）/ oss（阿里云）
    kb-bucket: zhixing-sources   # 全局知识库桶（私有），文档按 collectionName 目录隔离；OSS 桶名全局唯一，生产需按部署覆盖
    asset-bucket: zhixing-assets # 多模态资产桶（公共读），PDF 抽出的图片等供浏览器匿名直连预览
    s3:
      endpoint: http://localhost:9000
      access-key: rustfsadmin
      secret-key: rustfsadmin
      region: us-east-1
      path-style: true
      public-url:                # 内外网端点不同时配置，留空回退 endpoint
    oss:
      endpoint: https://oss-cn-hangzhou.aliyuncs.com
      access-key: ${OSS_ACCESS_KEY:}
      secret-key: ${OSS_SECRET_KEY:}
      region: cn-hangzhou
      public-url:                # 虚拟主机式基址（含 bucket 子域），如 https://zhixing-assets.oss-cn-hangzhou.aliyuncs.com；留空由 endpoint 推导
```

### 6.2 rag.vector / rag.keyword / rag.graph（三引擎开关）

```yaml
  vector:
    type: pg                     # 可选 milvus / pg

  keyword:
    type: none                   # 可选 none / es
    es:
      uris: http://127.0.0.1:9200
      index: zhixing_keyword_store   # 全库共享索引，按 collection_name 字段区分知识库
      analyzer: ik_max_word
      search-analyzer: ik_smart

  graph:
    type: none                   # 图谱后端总开关，可选 none / lightrag；是否参与检索、是否写入分别由
                                 # rag.search.channels.graph.enabled 与 ingestion 相关开关独立控制
    lightrag:
      base-url: http://127.0.0.1:9621
      query-mode: hybrid
    embedding-model: qwen-emb-8b # 与图谱后端的 SiliconFlow Qwen3-Embedding-8B 配置一致
```

Milvus 独立段（非 rag 前缀）：`milvus.uri: http://localhost:19530`。

### 6.3 rag.default（全局默认/SSE）

```yaml
  default:
    collection-name: zhixing_default_store   # 默认向量集合
    dimension: 1536
    metric-type: COSINE
    sse-timeout-ms: 300000                   # SSE 全局超时（毫秒），默认 5 分钟
```

### 6.4 rag.query-rewrite / rag.rerank / rag.citation

```yaml
  query-rewrite:
    enabled: true                # 多问题改写总开关
  rerank:
    enabled: true                # 重排总开关
  citation:
    enabled: true                # 回答行内引用角标 [N](#cite-N)：开启动态追加引用规则并为资料注入编号，增加首字延迟；
                                 # 关闭不影响文档级来源面板
```

### 6.5 rag.rate-limit（全局公平限流）

```yaml
  rate-limit:
    global:
      enabled: true
      max-concurrent: 10         # 全局最大并发问答数
      max-wait-seconds: 15       # 入队最长等待
      lease-seconds: 30          # 租约时长（崩溃自动释放）
      poll-interval-ms: 200      # 出队轮询间隔（Redis Lua 原子认领）
```

**公平限流实现语义**（官方课程文章，实现必须体现）：基于 Redis 信号量 + 有序集合（ZSET）+ Pub/Sub 通知的分布式排队限流——请求先入 ZSET 排队；Lua 脚本（`lua/queue_claim_atomic.lua`，全文见附录 A）原子判断是否在队头窗口内再出队；信号量控制最大并发数并支持许可自动过期（防死锁）；跨实例通过 Pub/Sub 广播唤醒，本地合并通知避免惊群效应；排队超时自动踢出；全程 SSE 推送排队状态。

### 6.6 rag.memory（会话记忆）

```yaml
  memory:
    history-keep-turns: 8        # 原文保留轮数
    summary-enabled: true        # 超出后摘要压缩
    summary-start-turns: 9
    summary-max-chars: 400
    title-max-length: 30
```

### 6.7 rag.semaphore（分布式信号量）

```yaml
  semaphore:
    document-upload:
      name: rag:document:upload
      max-concurrent: 10
      max-wait-seconds: 5
      lease-seconds: 300
```

### 6.8 rag.knowledge.schedule（定时摄取调度）

```yaml
  knowledge:
    schedule:
      scan-delay-ms: 10000
      lock-seconds: 900
      batch-size: 20
      min-interval-seconds: 60
```

### 6.9 rag.mcp（外部 MCP 工具服务）

```yaml
  mcp:
    servers:
      - name: default
        url: http://localhost:9099       # 即 zhixing-mcp-server 的地址（端口 9099，路径 /mcp）
```

### 6.10 rag.search（检索漏斗：作用域、四通道、融合）

```yaml
  search:
    # 检索漏斗三段预算，各自独立、单调收窄，启动时校验 recall-budget ≥ default-top-k 且 rerank-candidate-limit ≥ default-top-k
    default-top-k: 10           # ③ 最终进 LLM 的条数（产品语义的 topK）
    recall-budget: 20           # ① 每通道召回条数（绝对值，向量/关键词/图谱共用）；须 ≥ default-top-k，0=回退 default-top-k
    scope:                      # 检索作用域（与 channels 平级、三条通道共读；判定只看 KB 意图最高分）
      min-intent-score: 0.4        # 低于此分的意图节点不参与「是否收窄」的判定
      confidence-threshold: 0.6    # KB 意图最高分低于此值 → 退化为全库检索
      supplement-ratio: 0.25       # 定向时各通道划给「未命中库」的保底比例；0=关闭补充路
    channels:
      timeout-ms: 15000            # 单通道查询超时上限（毫秒）
      vector:
        enabled: true              # 向量通道总开关
      keyword:
        enabled: false             # 关键词通道开关（需 rag.keyword.type=es 才有实现）
      graph:
        enabled: false             # 图谱通道开关：false 不参与问答召回（后台可视化照常）；置 true 前需先开 rag.graph.type=lightrag
      web-search:
        enabled: false             # Web 搜索通道开关
        count: 5
        timeout-seconds: 10
        api-key: ${YDC_API_KEY:}
    fusion:
      strategy: rrf                # 融合策略：RRF
      rrf-k: 20                    # k=60 会过度平滑名次；调低至 20 让头部更有区分度
      rerank-candidate-limit: 40   # ② RRF 融合后送入 Rerank 的候选池上限，<=0 不截断（经验值 40~100）
      channel-weights:
        vector: 1.0
        keyword: 1.0
        graph: 0.8
        web-search: 0.5
```

### 6.11 rag.trace（链路追踪）

```yaml
  trace:
    enabled: true
    max-error-length: 1000
```

### 6.12 rag.image-parse（图片解析/图生文）

```yaml
  image-parse:
    description-prompt: |-
      请把这张图片的内容转写成一段自包含的知识文本，用于知识库检索与问答，不要描述颜色、布局、字体等视觉样式。要求：
      1. 开头用一两句话说明这张图是什么（主题、类型、用途），让人不看图也能明白讲的是什么。
      2. 随后按图中的分组、层级、流程关系，完整转写所有文字内容（OCR），保留每个分组标题与其下属条目的归属关系，不要遗漏任何文字。
      3. 若是图表、架构图或流程图，请补充说明各部分之间的关系（如包含、调用、先后顺序），而不只是罗列文字。
      4. 保持术语准确完整，表述贴近用户可能的提问方式。
      5. 最后另起一行，用一句话自然引出图片（例如"下方为该内容对应的原始图片："），以便在这段文字后紧接着展示图片。
    max-output-tokens: 4096
```

### 6.13 MinerU（独立顶层段，PDF/Word/PPT 解析）

```yaml
mineru:
  api-url: https://mineru.net/api/v4
  api-key: ${MINERU_API_KEY:}
  poll-interval-seconds: 5
  timeout-seconds: 300
  enable-table: true
  enable-formula: true
  ocr: false
  language: ch
  concurrency-limit: 5
  semaphore-name: rag:mineru:parse
  max-wait-seconds: 30
  lease-seconds: 900
```

## 7. 顶层开关与其余配置段

### 7.1 顶层开关段（品牌前缀段；目标系统统一以 `zhixing` 为前缀，三键结构冻结）

```yaml
zhixing:
  engine:
    type: workflow   # 执行架构档位：workflow（v1 编排管线）/ agent（v2 ReAct 架构，RAG 管线降级为主 Agent 的一个 Tool）
  demo-mode: false   # 演示模式（DemoModeInterceptor + DemoModeProperties）
  eval:
    enabled: true    # 评测端点开关（rag.eval.EvalController/EvalProperties）。
                     # 消歧（v1.0.1）：yaml 此处为「开发态示例值」；装配语义由 endpoints.md §0.9 冻结
                     # （@ConditionalOnProperty havingValue=true → 未配置时不装配，生产建议 false）。两处不矛盾。
```

说明：`engine.type` 决定编排档位（OrchestrationProperties/OrchestrationMode）；**agent 档位为展示级接缝**（无引擎运行时、聊天链路无档位分支），语义冻结见 structure.md §10（v1.1.2）。

### 7.2 sa-token

```yaml
sa-token:
  token-name: Authorization
  timeout: 2592000           # 30 天
  is-concurrent: true
  is-share: false
  token-style: simple-uuid
  is-log: false
  is-print: false
```

配套 `com.zhixing.user.config.SaTokenConfig / SaTokenStpInterfaceImpl / UserContextInterceptor`。

### 7.3 mybatis-plus

无显式 `mybatis-plus:` 配置段——采用默认约定 + 框架层 Bean 装配：`zhixing-framework` 的 `DataBaseConfiguration` 注册 `MybatisPlusInterceptor`（内含 `PaginationInnerInterceptor(DbType.POSTGRE_SQL)`）与 `MyMetaObjectHandler`（公共字段自动填充）；乐观锁/分页依赖 `mybatis-plus-jsqlparser`；mapper 经启动类 `@MapperScan` 5 包扫描（见 structure.md §4）。

### 7.4 日志与审计

- 操作审计：bizlog-sdk（`@EnableLogRecord(tenant = "zhixing", proxyTargetClass = true)`），落 `BizChangeLog*` 系列（audit 包），后台页 /admin/change-logs
- RAG 链路追踪：`rag.trace.*`（落 RagTraceRun/RagTraceNode 表，后台页 /admin/traces）；AOP 切面 `RagTraceAspect`；框架层 `RagTraceContext/RagTraceNode/RagStreamTraceSupport`
- 配置诊断：`RetrievalConfigEnvironmentPostProcessor`（spring.factories 最前置校验通道配置一致性）+ `RetrievalConfigFailureAnalyzer`（把 `RetrievalConfigException` 渲染成 APPLICATION FAILED TO START 报告）

## 8. 环境变量清单（名称 + 用途 + 默认值）

| 环境变量 | 用途 | 默认值 |
|---|---|---|
| `unique-name` | 实例隔离后缀，拼接进 `spring.application.name` 与 RocketMQ producer group | 空（`${unique-name:}`） |
| `BAILIAN_API_KEY` | 百炼供应商 API Key（chat/embedding/rerank/vlm） | 空 |
| `SILICONFLOW_API_KEY` | SiliconFlow 供应商 API Key（chat/embedding） | 空 |
| `DEEPSEEK_API_KEY` | DeepSeek 供应商 API Key | 空 |
| `ZHIPU_API_KEY` | 智谱供应商 API Key | 空 |
| `OSS_ACCESS_KEY` | 阿里云 OSS AccessKey（`rag.storage.type=oss` 时） | 空 |
| `OSS_SECRET_KEY` | 阿里云 OSS SecretKey | 空 |
| `YDC_API_KEY` | Web 检索通道（web-search channel）API Key | 空 |
| `MINERU_API_KEY` | MinerU SaaS 解析 API Key | 空 |
| `VITE_API_BASE_URL`（前端） | 后端 API 基址 | `/api/zhixing` |
| `VITE_APP_NAME`（前端） | 应用显示名 | `知行 智能问答` |

## 9. 依赖坐标总表（groupId:artifactId:version）

| 依赖 | 坐标 | 版本 | 管理方式 |
|---|---|---|---|
| Spring Boot BOM | org.springframework.boot:spring-boot-dependencies | 3.5.7 | import |
| Tika BOM | org.apache.tika:tika-bom（含 tika-core、tika-parsers-standard-package） | 3.2.3 | import |
| Milvus SDK | io.milvus:milvus-sdk-java | 2.6.6 | dependencyManagement |
| Hutool | cn.hutool:hutool-all | 5.8.37 | dependencyManagement |
| MyBatis-Plus | com.baomidou:mybatis-plus-spring-boot3-starter | 3.5.14 | dependencyManagement |
| MyBatis-Plus JSQLParser | com.baomidou:mybatis-plus-jsqlparser | 3.5.14 | dependencyManagement |
| PGVector | com.pgvector:pgvector | 0.1.6 | bootstrap 模块直写版本 |
| PostgreSQL 驱动 | org.postgresql:postgresql | BOM 管理 | spring-boot-dependencies |
| AWS S3 SDK | software.amazon.awssdk:s3 | 2.40.2 | dependencyManagement |
| 阿里云 OSS | com.aliyun.oss:aliyun-sdk-oss | 3.18.5 | dependencyManagement |
| Mockito | org.mockito:mockito-core | 5.20.0 | dependencyManagement（test；surefire 以 -javaagent 挂载） |
| OkHttp MockWebServer | com.squareup.okhttp3:mockwebserver | 4.12.0 | bootstrap 模块（test） |
| Sa-Token | cn.dev33:sa-token-spring-boot3-starter / sa-token-redis-template | 1.43.0 | dependencyManagement |
| TTL | com.alibaba:transmittable-thread-local | 2.14.5 | dependencyManagement |
| Redisson | org.redisson:redisson-spring-boot-starter | 4.0.0 | dependencyManagement |
| RocketMQ | org.apache.rocketmq:rocketmq-spring-boot-starter | 2.3.5 | dependencyManagement |
| CommonMark | org.commonmark:commonmark / commonmark-ext-gfm-tables | 0.22.0 | dependencyManagement |
| Batik | org.apache.xmlgraphics:batik-transcoder / batik-codec | 1.18 | dependencyManagement |
| OkHttp | com.squareup.okhttp3:okhttp | 4.12.0 | dependencyManagement |
| MCP SDK | io.modelcontextprotocol.sdk:mcp / mcp-json-jackson2 | 1.1.2 | dependencyManagement |
| 操作审计 | io.github.mouzt:bizlog-sdk | 3.0.6 | dependencyManagement（bootstrap 中排除 spring-boot-starter/hibernate-validator/lombok） |
| JSR-303 | javax.validation:validation-api | 2.0.1.Final | dependencyManagement |
| Elasticsearch 客户端 | co.elastic.clients:elasticsearch-java | BOM 管理 | spring-boot-dependencies |
| Guava / Gson / AspectJWeaver | com.google.guava:guava；com.google.code.gson:gson；org.aspectj:aspectjweaver | BOM 管理 | spring-boot-dependencies |
| Lombok | org.projectlombok:lombok | BOM 管理 | 根 POM 全局依赖 |
| Spotless 插件 | com.diffplug.spotless:spotless-maven-plugin | 2.22.1 | build 插件 |
| spring-boot-maven-plugin | org.springframework.boot:spring-boot-maven-plugin | ${spring-boot.version}=3.5.7 | pluginManagement + repackage |

## 10. 工具服务（zhixing-mcp-server）配置全文

```yaml
server:
  port: 9099

spring:
  application:
    name: zhixing-mcp-server
```

MCP 端点：Streamable HTTP Servlet 注册于 `/mcp`；`serverInfo("zhixing-mcp-server", "0.0.1")`；注册工具：`sales_query`、`ticket_query`、`weather_query`、`youcom_search`。主应用通过 `rag.mcp.servers`（name=default，url=http://localhost:9099）接入本服务。

## 11. 模型路由与容错实现语义（官方课程文章，实现必须体现）

- **三态熔断器**：CLOSED → OPEN → HALF_OPEN，每个模型候选独立维护健康状态；失败次数达 `ai.selection.failure-threshold` 自动熔断；冷却期 `open-duration-ms` 后进入半开放行探测请求；探测成功恢复、失败继续熔断。配合优先级降级链，一个模型挂了自动切下一个候选，业务层无感知。
- **首包探测缓冲**（ProbeBufferingCallback 装饰器）：首包探测阶段**缓冲所有事件**，确保模型切换时用户端不会收到半截的脏数据——切换完成后一次性放出已缓冲的正确流。
- **多模型路由**：候选按 `tiers` 三档（fast/standard/deep）组织优先级，按档位超时（5s/30s/120s）控制切换边界。


## 附录 A：`lua/queue_claim_atomic.lua` 全文（v1.0.2 补，交接轮闭环台账 §6 缺口）

> 队列原子认领 Lua 脚本逐字收录；窗口 7 施工时逐字落盘至 `bootstrap/src/main/resources/lua/queue_claim_atomic.lua`，消费点 `rag/service/ratelimit/FairDistributedRateLimiter`（classpath 加载，路径常量见 structure.md §5.2）。与 §6.5 公平限流实现语义配套：队头窗口判定 + 僵尸条目清理 + 原子出队（返回 `{1, score}` 便于必要时按原位次重入队）。

````lua
-- 当请求位于允许的队头窗口内时，进行出队 claim；同时清理过期僵尸条目
-- KEYS[1]: 队列 ZSET Key
-- ARGV[1]: 请求 ID
-- ARGV[2]: 最大可进入的 rank（可用许可数）
-- ARGV[3]: entry 存活标记 Key 前缀（Java 侧已 set with TTL，缺失即视为僵尸）
local queueKey = KEYS[1]
local requestId = ARGV[1]
local maxRank = tonumber(ARGV[2])
local entryPrefix = ARGV[3]

-- 取头部窗口 + 额外 slack：slack 用于在僵尸密集时尽量推进存活条目至 maxRank 之内
local slack = 16
local headEntries = redis.call('ZRANGE', queueKey, 0, maxRank + slack - 1)

local liveRank = -1
local liveCount = 0
for i = 1, #headEntries do
    local member = headEntries[i]
    if redis.call('EXISTS', entryPrefix .. member) == 1 then
        if member == requestId then
            liveRank = liveCount
        end
        liveCount = liveCount + 1
    else
        -- 僵尸（Java 侧 entry 标记已 TTL 过期或被显式删除），从队列移除
        redis.call('ZREM', queueKey, member)
    end
end

-- 不在存活队头窗口内（要么不在队列、要么落在 maxRank 之外）
if liveRank < 0 or liveRank >= maxRank then return {0} end

-- 获取原始 score（便于必要时按原位次重入队）
local score = redis.call('ZSCORE', queueKey, requestId)

-- 出队 claim：同步删除 entry 标记，避免后续被自己误判
redis.call('ZREM', queueKey, requestId)
redis.call('DEL', entryPrefix .. requestId)

return {1, score}
````

> 状态：已冻结 v1.0.3（v1.0.3 变更：§5.5 维度语义补充——嵌入请求体必须携带 `dimensions` 参数）。变更须经主控仲裁后更新版本号并广播全部轨道。
