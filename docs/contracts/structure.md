# 知行模块拓扑与包结构契约（structure · v1.1.5）

> 本契约为知行工程的结构冻结规格：模块拓扑、依赖方向、每模块完整包树、启动类与扫描配置、前端工程结构。全部轨道的「车道边界」以本契约为准。
> 命名总约定：系统名「知行」；groupId `com.zhixing`；根 artifactId `zhixing`；模块 `zhixing-bootstrap` / `zhixing-framework` / `zhixing-infra-ai` / `zhixing-mcp-server`；根包 `com.zhixing`；context-path `/api/zhixing`；审计 tenant `zhixing`；S3 桶 `zhixing-sources` / `zhixing-assets`；默认向量集合 `zhixing_default_store`；ES 索引 `zhixing_keyword_store`。`rag.*` 配置键族属对外契约，逐字保留（`rag` 为通用技术词，非品牌词）；带品牌前缀的顶层开关段统一以 `zhixing` 作为前缀段（键结构不变，仅前缀随目标品牌替换）。

## 1. 技术基线

- Java 17，Spring Boot 3.5.7（Maven 多模块聚合工程，聚合 POM packaging=pom）
- 持久层：PostgreSQL + HikariCP + MyBatis-Plus（spring-boot3-starter）；可选 Milvus 2.6.6 / PGVector(0.1.6) 双向量引擎；可选 Elasticsearch（co.elastic.clients:elasticsearch-java，版本由 Spring Boot BOM 管理）
- 中间件：Redis（spring-data-redis + Redisson 4.0.0 + Sa-Token 1.43.0 redis-template）、RocketMQ 2.3.5
- AI 基础设施：自研 OpenAI 兼容协议客户端（OkHttp 4.12.0 + SSE 解析），MCP SDK 1.1.2（io.modelcontextprotocol.sdk）
- 文档解析：Tika 3.2.3（tika-bom）、commonmark 0.22.0、Batik 1.18、MinerU SaaS 客户端
- 安全/审计：Sa-Token 1.43.0、bizlog-sdk 3.0.6（io.github.mouzt）
- 工具库：Hutool 5.8.37、Guava（BOM 管理）、Gson（BOM）、TTL 2.14.5、AspectJWeaver（BOM）
- 前端：React 18 + TypeScript + Vite 5 + TailwindCSS 3（详见 §6）

## 2. Maven 模块清单与依赖方向

### 2.1 聚合根 POM（`pom.xml`）

- groupId `com.zhixing`，artifactId `zhixing`，version `0.0.1-SNAPSHOT`，packaging `pom`，name `zhixing-ai`
- 描述：RAG 综合智能体——基于 Spring Boot 的智能文档处理与检索系统，集成向量数据库，具备智能问答、知识库、会话记忆、深度思考等能力
- `<modules>`：`bootstrap`、`framework`、`infra-ai`、`mcp-server`。**命名裁决（v1.1）**：物理目录名与 artifactId 一律为**短名**（`bootstrap` / `framework` / `infra-ai` / `mcp-server`）；`zhixing-*` 仅作 `<name>` 显示名与逻辑模块称谓（Maven `-pl` 参数用短名，如 `-pl framework`）。
- 根级 `<properties>`（全部子模块继承）：

| 属性 | 值 |
|---|---|
| java.version | 17 |
| spring-boot.version | 3.5.7 |
| milvus-sdk.version | 2.6.6 |
| tika.version | 3.2.3 |
| hutool-all.version | 5.8.37 |
| mybatis-plus-spring-boot3-starter.version | 3.5.14 |
| s3.version | 2.40.2 |
| aliyun-oss.version | 3.18.5 |
| mockito-core.version | 5.20.0 |
| sa-token.version | 1.43.0 |
| transmittable-thread-local.version | 2.14.5 |
| redisson.version | 4.0.0 |
| rocketmq-spring-boot-starter.version | 2.3.5 |
| commonmark.version | 0.22.0 |
| batik.version | 1.18 |
| okhttp.version | 4.12.0 |
| mcp-sdk.version | 1.1.2 |
| bizlog-sdk.version | 3.0.6 |
| javax-validation-api.version | 2.0.1.Final |
| spotless-maven-plugin.version | 2.22.1 |
| maven-surefire-plugin.version | 3.5.4（v1.1.3 增，必须钉 3.x——`@{argLine}` 延迟替换语法需 surefire 2.17+；未钉版本时 Maven 内置默认 2.12.4 会把字面量 `@{argLine}` 传给测试 JVM（被当作 @argfile）直接崩溃） |
| maven-compiler-plugin.version | 3.13.0（v1.1.3 增，必须钉 3.6.1+——Maven 3.8.5 内置默认 3.1 不认识 `<parameters>` 配置项（静默忽略）；Spring 6 参数名解析只认 MethodParameters 属性，不钉版本则 `#参数名` SpEL 键解析为 null） |
| argLine | （空属性。surefire 的 `@{argLine}` 需要该属性存在；未接入 jacoco 时给出空默认值，避免 fork 出的测试 JVM 收到字面量 `@{argLine}` 崩溃） |

- 根级 `<dependencyManagement>`（import 型 BOM + 直管坐标）：
  - `org.springframework.boot:spring-boot-dependencies:${spring-boot.version}`（pom/import）
  - `org.apache.tika:tika-bom:${tika.version}`（pom/import）
  - `io.milvus:milvus-sdk-java:${milvus-sdk.version}`
  - `cn.hutool:hutool-all:${hutool-all.version}`
  - `com.baomidou:mybatis-plus-spring-boot3-starter:${mybatis-plus-spring-boot3-starter.version}`
  - `com.baomidou:mybatis-plus-jsqlparser:${mybatis-plus-spring-boot3-starter.version}`
  - `software.amazon.awssdk:s3:${s3.version}`
  - `com.aliyun.oss:aliyun-sdk-oss:${aliyun-oss.version}`
  - `org.mockito:mockito-core:${mockito-core.version}`（scope test）
  - `cn.dev33:sa-token-spring-boot3-starter:${sa-token.version}`
  - `cn.dev33:sa-token-redis-template:${sa-token.version}`
  - `com.alibaba:transmittable-thread-local:${transmittable-thread-local.version}`
  - `org.redisson:redisson-spring-boot-starter:${redisson.version}`
  - `org.apache.rocketmq:rocketmq-spring-boot-starter:${rocketmq-spring-boot-starter.version}`
  - `org.commonmark:commonmark:${commonmark.version}`、`org.commonmark:commonmark-ext-gfm-tables:${commonmark.version}`
  - `org.apache.xmlgraphics:batik-transcoder:${batik.version}`、`org.apache.xmlgraphics:batik-codec:${batik.version}`
  - `com.squareup.okhttp3:okhttp:${okhttp.version}`
  - `io.modelcontextprotocol.sdk:mcp:${mcp-sdk.version}`、`io.modelcontextprotocol.sdk:mcp-json-jackson2:${mcp-sdk.version}`
  - `io.github.mouzt:bizlog-sdk:${bizlog-sdk.version}`
  - `javax.validation:validation-api:${javax-validation-api.version}`
- 根级全局依赖（所有模块继承）：`org.springframework.boot:spring-boot-starter`、`org.springframework.boot:spring-boot-starter-test`（test）、`org.projectlombok:lombok`
- 根级 `<build><pluginManagement>`：`org.springframework.boot:spring-boot-maven-plugin`（version=${spring-boot.version}，execution goal `repackage`）
- 根级 `<build><plugins>`：
  - `maven-compiler-plugin`：`<version>${maven-compiler-plugin.version}</version>`（3.13.0，v1.1.3 增——Maven 3.8.5 内置默认 3.1 不认识 `<parameters>` 配置项会静默忽略，Spring 6 参数名解析只认 MethodParameters 属性）；source/target=${java.version}，encoding=UTF-8，`<parameters>true</parameters>`
  - `maven-dependency-plugin`：执行 goal `properties`
  - `maven-surefire-plugin`：`<version>${maven-surefire-plugin.version}</version>`（3.5.4，v1.1.3 增）；`<argLine>@{argLine} -javaagent:${org.mockito:mockito-core:jar}</argLine>`（mockito 以 agent 方式挂载，配合 maven-dependency-plugin 的 properties goal 解析 mockito jar 路径）
  - `com.diffplug.spotless:spotless-maven-plugin:${spotless-maven-plugin.version}`：`<java><licenseHeader><file>${maven.multiModuleProjectDirectory}/resources/format/copyright.txt</file>`；execution goal `apply` 绑定 phase `compile`（编译期自动格式化/补许可证头）。copyright.txt 内容为 Apache License 2.0 标准注释头
- 仓库根 `lombok.config`：

```properties
# this config is to ignore lombok code in jacoco
config.stopBubbling = true
lombok.addLombokGeneratedAnnotation = true

# fix @Data callSuper=false
lombok.equalsAndHashCode.callSuper = skip

lombok.copyableAnnotations += org.springframework.beans.factory.annotation.Qualifier
```

### 2.2 依赖方向图

```
                    ┌──────────────────────────────┐
                    │  zhixing (root, pom 聚合)     │
                    └──────┬──────┬──────┬────────┘
                           │      │      │（parent + modules）
              ┌────────────▼──┐ ┌─▼────────────┐  ┌───▼────────────────┐
              │zhixing-bootstrap│ │zhixing-infra-ai│ │ zhixing-mcp-server │
              │  (主应用可执行) │ │ (AI 基础设施)  │ │ (独立工具服务,可执行)│
              └───┬───────┬────┘ └───────┬──────┘  └────────────────────┘
                  │       │              │
                  │       └──────►───────┤
                  │  (依赖 infra-ai)     │ 依赖 framework
                  └────────►─────────────▼
                              ┌──────────────────┐
                              │ zhixing-framework │
                              │  (通用框架层)      │
                              └──────────────────┘
```

- `zhixing-bootstrap` → 依赖 `com.zhixing:framework:${project.version}`、`com.zhixing:infra-ai:${project.version}`（业务实现与装配全部位于 bootstrap 模块）
- `zhixing-infra-ai` → 依赖 `com.zhixing:framework:${project.version}` + `com.squareup.okhttp3:okhttp`
- `zhixing-framework` → 仅第三方依赖（清单见 [framework-api.md](./framework-api.md) §1）
- `zhixing-mcp-server` → 不依赖任何内部模块（完全独立），仅 `spring-boot-starter-web` + `io.modelcontextprotocol.sdk:mcp` + `mcp-json-jackson2`
- spring-boot-maven-plugin（继承根 pluginManagement 的 repackage 配置）只在 `zhixing-bootstrap` 与 `zhixing-mcp-server` 两个可执行模块的 `<build><plugins>` 中声明

### 2.3 zhixing-bootstrap 模块第三方依赖清单（pom 全量）

spring-boot-starter-web；io.milvus:milvus-sdk-java；co.elastic.clients:elasticsearch-java（BOM 版本，注释：关键词检索可选，仅 `rag.keyword.type=es` 时使用）；org.apache.tika:tika-parsers-standard-package；org.apache.tika:tika-core；org.commonmark:commonmark；org.commonmark:commonmark-ext-gfm-tables；org.apache.xmlgraphics:batik-transcoder；org.apache.xmlgraphics:batik-codec；org.postgresql:postgresql；com.pgvector:pgvector:0.1.6；spring-boot-starter-jdbc；software.amazon.awssdk:s3；com.aliyun.oss:aliyun-sdk-oss（`rag.storage.type=oss` 时启用）；org.mockito:mockito-core（test）；com.squareup.okhttp3:mockwebserver:${okhttp.version}（test，图谱客户端 HTTP 桩测试）；spring-boot-starter-validation；io.modelcontextprotocol.sdk:mcp；io.modelcontextprotocol.sdk:mcp-json-jackson2；io.github.mouzt:bizlog-sdk（** exclusions：org.springframework.boot:spring-boot-starter、org.hibernate.validator:hibernate-validator、org.projectlombok:lombok）；javax.validation:validation-api。

## 3. 各模块完整包树（每个 Java 包及类名清单）

以下根包统一为 `com.zhixing`（源码根 `src/main/java/com/zhixing`）。

### 3.0 车道映射表（v1.1 增，主控仲裁；各窗口「只动本轨包」的机检依据）

bootstrap 内部包树按业务域组织，与轨道并非一一对应，以下为**权威归属裁决**（含跨包例外；未列出的 rag/ 包默认归窗口 7）：

| 窗口/轨道 | 拥有的包（含跨包例外） |
|---|---|
| 窗口 1 framework | `zhixing-framework` 全模块（物理目录 `framework/`） |
| 窗口 2 infra-ai | `zhixing-infra-ai` 全模块（物理目录 `infra-ai/`） |
| 窗口 3 mcp-server | `zhixing-mcp-server` 全模块（物理目录 `mcp-server/`） |
| 窗口 4 存储与摄取 | `knowledge/**`、`ingestion/**`（含 `ingestion/service/IntentTreeService(Impl)`）、`core/**`、`rag/core/{vector,keyword,storage}`（**跨包例外**，schema.md §4 同款裁决）、`rag/controller/{IntentTreeController, QueryTermMappingController}`（其 request/vo 配套文件随 Controller 同轨）、`rag/dao` 中 `IntentNodeDO/QueryTermMappingDO(+Mapper)`、`rag/service/QueryTermMappingAdminService(Impl)`、`rag/config` 中存储/向量/关键词相关（MilvusConfig、EsClientConfig、StorageClientConfig、StorageInitializer、VectorSpaceInitializer、RagStorageProperties、KeywordProperties、GraphSyncVectorStorePostProcessor、KeywordSyncVectorStorePostProcessor、GraphProperties）+ `rag/config/validation/**` 五类（**跨包例外 v1.1.1**：EnvironmentPostProcessor/FailureAnalyzer 为启动期基础设施，spring.factories 注册类必须同批落地，否则主应用启动失败）+ **集成地基**：`ZhixingApplication`、`application.yaml`、`META-INF/spring.factories`、`lua/queue_claim_atomic.lua`（文件由主控补全文，见台账 §6）+ `infra/config/InfraAiConfiguration.java`（**跨包例外 v1.1.4**：infra-ai Spring 装配层缺失补位，ST-5 交付；窗口 7 消费 Bean 不重复装配）+ **第二波补遗跨包例外（v1.1.5）**：`rag/service/FileStorageService`、`rag/service/impl/DefaultFileStorageService`、`rag/dto/StoredFileDTO`（文件存储服务，被上传 / 刷新 / 清理 / 图片解析 / 富文档解析消费）、`rag/controller/request/DocumentSourceRequest`（摄取任务创建请求消费） |
| 窗口 5 认证与用户 | `user/**` + **跨包例外**：`rag/config/{DemoModeInterceptor, DemoModeProperties, WebConfig}`（三段拦截器链装配） |
| 独立仓库 | 前端 `zhixing-web`（窗口 6/9） |
| 窗口 7 RAG 主链路 | `rag/**` 其余全部（controller 除窗口 4 的两个与窗口 8 的 `AgentProfileController`、`SampleQuestionController`；core 除窗口 4 三子包与窗口 8 的 `rag/core/prompt`；service 运行时除文件存储服务与窗口 8 的 agent / 示例问题服务；dao 其余；config 其余；aop/constant/dto/enums/eval/mq/trace/util）+ `RagTraceController` 全套 trace 链。**前置（v1.1.5）**：`rag/core/prompt` 归窗口 8，窗口 7 的意图 / 改写 / MCP / 记忆摘要 / 流式管线以其为前置（AA-1 → RM-5 / RM-7 / RM-8） |
| 窗口 8 Agent+admin | `admin/**`、`audit/**` + **跨包例外**：`rag/config/{OrchestrationMode, OrchestrationProperties}` + `rag/controller/AgentProfileController` + `rag/service/AgentProfileAdminService(Impl)`、`rag/core/prompt` 与 `rag/dao` 的 AgentProfile*/AgentPrompt*（agent 域配套）+ **示例问题全套（v1.1.5 暂划窗口 8，台账 §22 拍板项②；待操作者确认，确认前示例问题票不派发，若改回窗口 7 由主控改表）**：`rag/controller/SampleQuestionController`（其 request/vo 配套随 Controller 同轨）、`rag/service/SampleQuestionService(Impl)`、`rag/dao` 的 `SampleQuestionDO(+Mapper)` + **审计埋点跨包例外（v1.1.5）**：在参考实现有埋点的已合并写服务实现上加审计注解（仅注解，不改业务逻辑） |
| 窗口 9 | 前端联调（窗口 6 同仓库，联调段） |

> 车道冲突裁决原则：跨包类「谁消费语义归谁」不成立时，按「管理配置端点归数据轨（窗口 4）、运行时消费归主链路轨（窗口 7）、认证装配归认证轨（窗口 5）、agent 域归窗口 8」划分；新增认领必须先经主控仲裁改本表。

### 3.1 zhixing-bootstrap（主应用：业务 + 装配 + 启动）

```
com/zhixing/
├── ZhixingApplication.java                    ← 启动类（见 §4）
├── admin/                                     ← 管理后台聚合页
│   ├── controller/
│   │   └── DashboardController.java
│   ├── controller/vo/
│   │   ├── DashboardOverviewGroupVO.java
│   │   ├── DashboardOverviewKpiVO.java
│   │   ├── DashboardOverviewVO.java
│   │   ├── DashboardPerformanceVO.java
│   │   ├── DashboardTrendPointVO.java
│   │   ├── DashboardTrendSeriesVO.java
│   │   └── DashboardTrendsVO.java
│   ├── service/
│   │   └── DashboardService.java
│   └── service/impl/
│       └── DashboardServiceImpl.java
├── audit/                                     ← 业务变更日志（bizlog）
│   ├── constant/
│   │   ├── BizChangeBizType.java
│   │   └── BizChangeOperationType.java
│   ├── controller/
│   │   └── BizChangeLogController.java
│   ├── controller/request/
│   │   └── BizChangeLogPageRequest.java
│   ├── controller/vo/
│   │   └── BizChangeLogVO.java
│   ├── dao/entity/
│   │   └── BizChangeLogDO.java
│   ├── dao/mapper/
│   │   └── BizChangeLogMapper.java
│   ├── service/
│   │   └── BizChangeLogService.java
│   ├── service/impl/
│   │   ├── BizChangeLogRecordService.java
│   │   ├── BizChangeLogServiceImpl.java
│   │   └── ZhixingOperatorGetService.java     ← 操作人获取（ILogRecordService 配套）
│   └── support/
│       └── BizChangeLogContext.java
├── core/                                      ← 文档处理内核：解析/分块/摄取
│   ├── chunk/
│   │   ├── ChunkingService.java
│   │   ├── blockaware/
│   │   │   ├── BlockAwareChunkerDispatcher.java
│   │   │   ├── BlockChunker.java
│   │   │   ├── ChunkContext.java
│   │   │   ├── ChunkPacker.java
│   │   │   ├── CodeChunker.java
│   │   │   ├── HeadingChunker.java
│   │   │   ├── HeadingHandler.java
│   │   │   ├── HtmlTableChunker.java
│   │   │   ├── ImageChunker.java
│   │   │   ├── ListChunker.java
│   │   │   ├── ParagraphChunker.java
│   │   │   └── TableChunker.java
│   │   ├── model/
│   │   │   ├── Chunk.java
│   │   │   ├── ChunkAssembler.java
│   │   │   ├── ChunkBudget.java
│   │   │   ├── ChunkDraft.java
│   │   │   ├── ChunkMetadata.java
│   │   │   └── EmbeddedChunk.java
│   │   └── text/
│   │       └── TextSplitter.java
│   ├── ingest/
│   │   ├── DefaultIngestionKernel.java
│   │   ├── DocumentRef.java
│   │   ├── IngestionKernel.java
│   │   ├── IngestionOutcome.java
│   │   ├── IngestionSpec.java
│   │   ├── VectorTarget.java
│   │   ├── embed/
│   │   │   └── ChunkEmbeddingService.java
│   │   └── sink/
│   │       ├── ChunkIndexWriter.java
│   │       └── ChunkSink.java
│   └── parser/
│       ├── BlockTextRenderer.java
│       ├── CsvDocumentParser.java
│       ├── DocumentParser.java
│       ├── MarkdownDocumentParser.java
│       ├── ParserType.java
│       ├── TextCleanupUtil.java
│       ├── TikaDocumentParser.java
│       ├── excel/
│       │   ├── ExcelDocumentParser.java
│       │   ├── ExcelHyperlinkResolver.java
│       │   ├── ExcelTableNormalizer.java
│       │   └── ExcelValueFormatter.java
│       ├── image/
│       │   ├── ImageDocumentParser.java
│       │   └── ImageParseProperties.java
│       ├── mime/
│       │   └── MimeTypeDetector.java
│       ├── mineru/
│       │   ├── BatchSubmitRequest.java
│       │   ├── BatchUploadTicket.java
│       │   ├── MinerUClient.java
│       │   ├── MinerUDocumentParser.java
│       │   ├── MinerUPollingExecutor.java
│       │   ├── MinerUProperties.java
│       │   ├── MinerUResultUnpacker.java
│       │   ├── MinerUStatus.java
│       │   └── MinerUTaskState.java
│       ├── model/
│       │   ├── AssetRef.java
│       │   ├── Block.java
│       │   ├── CodeBlock.java
│       │   ├── HeadingBlock.java
│       │   ├── HtmlTableBlock.java
│       │   ├── ImageBlock.java
│       │   ├── ListBlock.java
│       │   ├── ParagraphBlock.java
│       │   ├── ParsedDocument.java
│       │   ├── Provenance.java
│       │   └── TableBlock.java
│       └── registry/
│           ├── ParseProfile.java
│           └── ParserRegistry.java
├── infra/                                     ← AI 基础设施 Spring 装配（v1.1.4 跨包例外：ST-5 补位）
│   └── config/
│       └── InfraAiConfiguration.java          ← 由 AIModelProperties 组装 LLM/Embedding/Rerank/Vlm/Token 五个服务 Bean
├── ingestion/                                 ← 摄取流水线（controller / service / dao + 领域与节点引擎）
│   ├── controller/
│   │   ├── IngestionPipelineController.java
│   │   └── IngestionTaskController.java
│   ├── controller/request/
│   │   ├── IngestionPipelineCreateRequest.java
│   │   ├── IngestionPipelineNodeRequest.java
│   │   ├── IngestionPipelineUpdateRequest.java
│   │   └── IngestionTaskCreateRequest.java
│   ├── controller/vo/
│   │   ├── IngestionPipelineNodeVO.java
│   │   ├── IngestionPipelineVO.java
│   │   ├── IngestionTaskNodeVO.java
│   │   └── IngestionTaskVO.java
│   ├── dao/entity/
│   │   ├── IngestionPipelineDO.java
│   │   ├── IngestionPipelineNodeDO.java
│   │   ├── IngestionTaskDO.java
│   │   └── IngestionTaskNodeDO.java
│   ├── dao/mapper/
│   │   ├── IngestionPipelineMapper.java
│   │   ├── IngestionPipelineNodeMapper.java
│   │   ├── IngestionTaskMapper.java
│   │   └── IngestionTaskNodeMapper.java
│   ├── domain/
│   │   ├── context/  (DocumentSource.java, IngestionContext.java, NodeLog.java, StructuredDocument.java)
│   │   ├── enums/    (ChunkEnrichType.java, EnhanceType.java, IngestionNodeType.java, IngestionStatus.java, SourceType.java)
│   │   ├── pipeline/ (NodeConfig.java, PipelineDefinition.java)
│   │   ├── result/   (IngestionResult.java, NodeResult.java)
│   │   └── settings/ (ChunkerSettings.java, EnhancerSettings.java, EnricherSettings.java, IndexerSettings.java, ParserSettings.java)
│   ├── engine/
│   │   ├── ConditionEvaluator.java
│   │   ├── IngestionEngine.java
│   │   └── NodeOutputExtractor.java
│   ├── node/
│   │   ├── ChunkerNode.java
│   │   ├── EnhancerNode.java
│   │   ├── EnricherNode.java
│   │   ├── FetcherNode.java
│   │   ├── IndexerNode.java
│   │   ├── IngestionNode.java
│   │   └── ParserNode.java
│   ├── prompt/
│   │   ├── EnhancerPromptManager.java
│   │   └── EnricherPromptManager.java
│   ├── service/
│   │   ├── IngestionPipelineService.java
│   │   ├── IngestionTaskService.java
│   │   ├── IntentTreeService.java
│   │   └── impl/  (IngestionPipelineServiceImpl.java, IngestionTaskServiceImpl.java, IntentTreeServiceImpl.java)
│   ├── strategy/fetcher/
│   │   ├── DocumentFetcher.java
│   │   ├── FeishuFetcher.java
│   │   ├── FetchResult.java
│   │   └── HttpUrlFetcher.java
│   └── util/
│       ├── HttpClientHelper.java
│       ├── JsonResponseParser.java
│       └── PromptTemplateRenderer.java
├── knowledge/                                 ← 知识库/文档/分块 + 定时调度 + MQ
│   ├── config/
│   │   ├── KnowledgeScheduleProperties.java
│   │   ├── RagSemaphoreProperties.java
│   │   └── SemaphoreInitializer.java
│   ├── controller/
│   │   ├── KnowledgeBaseController.java
│   │   ├── KnowledgeChunkController.java
│   │   └── KnowledgeDocumentController.java
│   ├── controller/request/
│   │   ├── KnowledgeBaseCreateRequest.java
│   │   ├── KnowledgeBasePageRequest.java
│   │   ├── KnowledgeBaseUpdateRequest.java
│   │   ├── KnowledgeChunkBatchRequest.java
│   │   ├── KnowledgeChunkCreateRequest.java
│   │   ├── KnowledgeChunkPageRequest.java
│   │   ├── KnowledgeChunkUpdateRequest.java
│   │   ├── KnowledgeDocumentCreateRequest.java
│   │   ├── KnowledgeDocumentPageRequest.java
│   │   ├── KnowledgeDocumentUpdateRequest.java
│   │   └── KnowledgeDocumentUploadRequest.java
│   ├── controller/vo/
│   │   ├── IngestionSpecSchemaVO.java
│   │   ├── KnowledgeBaseVO.java
│   │   ├── KnowledgeChunkVO.java
│   │   ├── KnowledgeDocumentChunkLogVO.java
│   │   ├── KnowledgeDocumentSearchVO.java
│   │   └── KnowledgeDocumentVO.java
│   ├── dao/entity/
│   │   ├── KnowledgeBaseDO.java
│   │   ├── KnowledgeChunkDO.java
│   │   ├── KnowledgeDocumentChunkLogDO.java
│   │   ├── KnowledgeDocumentDO.java
│   │   ├── KnowledgeDocumentScheduleDO.java
│   │   └── KnowledgeDocumentScheduleExecDO.java
│   ├── dao/handler/
│   │   ├── GroundingChunkListTypeHandler.java
│   │   ├── JsonbTypeHandler.java
│   │   ├── SourceRefListTypeHandler.java
│   │   └── StringListTypeHandler.java
│   ├── dao/mapper/
│   │   ├── KnowledgeBaseMapper.java
│   │   ├── KnowledgeChunkMapper.java
│   │   ├── KnowledgeDocumentChunkLogMapper.java
│   │   ├── KnowledgeDocumentMapper.java
│   │   ├── KnowledgeDocumentScheduleExecMapper.java
│   │   └── KnowledgeDocumentScheduleMapper.java
│   ├── enums/
│   │   ├── DocumentStatus.java
│   │   ├── ProcessMode.java
│   │   ├── ScheduleRunStatus.java
│   │   └── SourceType.java
│   ├── filter/
│   │   └── UploadRateLimitFilter.java
│   ├── handler/
│   │   └── RemoteFileFetcher.java
│   ├── mq/
│   │   ├── KnowledgeBaseCleanupConsumer.java
│   │   ├── KnowledgeBaseCleanupTransactionChecker.java
│   │   ├── KnowledgeDocumentChunkConsumer.java
│   │   ├── KnowledgeDocumentChunkTransactionChecker.java
│   │   └── event/  (KnowledgeBaseCleanupEvent.java, KnowledgeDocumentChunkEvent.java)
│   ├── schedule/
│   │   ├── CronScheduleHelper.java
│   │   ├── DocumentStatusHelper.java
│   │   ├── KnowledgeDocumentScheduleJob.java
│   │   ├── ScheduleLockLease.java
│   │   ├── ScheduleLockManager.java
│   │   ├── ScheduleRefreshProcessor.java
│   │   ├── ScheduleStateContext.java
│   │   └── ScheduleStateManager.java
│   ├── service/
│   │   ├── KnowledgeBaseService.java
│   │   ├── KnowledgeChunkService.java
│   │   ├── KnowledgeDocumentScheduleService.java
│   │   ├── KnowledgeDocumentService.java
│   │   └── impl/  (ChunkMetadataResolver.java, KnowledgeBaseServiceImpl.java, KnowledgeChunkServiceImpl.java, KnowledgeDocumentScheduleServiceImpl.java, KnowledgeDocumentServiceImpl.java)
│   ├── sink/
│   │   └── RelationalChunkSink.java
│   └── support/
│       ├── IngestionSpecCodec.java
│       ├── IngestionSpecSchemaProvider.java
│       └── VectorTargetResolver.java
├── rag/                                       ← RAG 问答主业务
│   ├── aop/
│   │   └── RagTraceAspect.java
│   ├── config/                                ← RAG 装配与属性（26 类）
│   │   ├── ChatRateLimiterConfig.java
│   │   ├── DemoModeInterceptor.java
│   │   ├── DemoModeProperties.java
│   │   ├── EsClientConfig.java
│   │   ├── GraphProperties.java
│   │   ├── GraphSyncVectorStorePostProcessor.java
│   │   ├── GuidanceProperties.java
│   │   ├── HttpClientConfig.java
│   │   ├── KeywordProperties.java
│   │   ├── KeywordSyncVectorStorePostProcessor.java
│   │   ├── MemoryProperties.java
│   │   ├── MilvusConfig.java
│   │   ├── OrchestrationMode.java
│   │   ├── OrchestrationProperties.java
│   │   ├── RAGConfigProperties.java
│   │   ├── RAGDefaultProperties.java
│   │   ├── RAGRateLimitProperties.java
│   │   ├── RagStorageProperties.java
│   │   ├── RagTraceProperties.java
│   │   ├── SearchChannelProperties.java
│   │   ├── StorageClientConfig.java
│   │   ├── StorageInitializer.java
│   │   ├── ThreadPoolExecutorConfig.java
│   │   ├── Utf8ResponseFilter.java
│   │   ├── VectorSpaceInitializer.java
│   │   ├── WebConfig.java
│   │   └── validation/
│   │       ├── MemoryConfigValidator.java
│   │       ├── RetrievalChannelConfigValidator.java
│   │       ├── RetrievalConfigEnvironmentPostProcessor.java   ← 经 spring.factories 注册
│   │       ├── RetrievalConfigException.java
│   │       ├── RetrievalConfigFailureAnalyzer.java            ← 经 spring.factories 注册
│   │       └── ValidMemoryConfig.java
│   ├── constant/
│   │   └── RAGConstant.java
│   ├── controller/
│   │   ├── AgentProfileController.java
│   │   ├── ConversationController.java
│   │   ├── GraphController.java
│   │   ├── IntentTreeController.java
│   │   ├── MessageFeedbackController.java
│   │   ├── QueryTermMappingController.java
│   │   ├── RAGChatController.java
│   │   ├── RAGSettingsController.java
│   │   ├── RagTraceController.java
│   │   ├── RecommendedQuestionController.java
│   │   ├── SampleQuestionController.java
│   │   ├── request/
│   │   │   ├── AgentProfileSaveRequest.java
│   │   │   ├── AgentPromptSaveRequest.java
│   │   │   ├── ConversationCreateRequest.java
│   │   │   ├── ConversationUpdateRequest.java
│   │   │   ├── DocumentSourceRequest.java
│   │   │   ├── IntentNodeBatchRequest.java
│   │   │   ├── IntentNodeCreateRequest.java
│   │   │   ├── IntentNodeUpdateRequest.java
│   │   │   ├── MessageFeedbackRequest.java
│   │   │   ├── QueryTermMappingCreateRequest.java
│   │   │   ├── QueryTermMappingPageRequest.java
│   │   │   ├── QueryTermMappingUpdateRequest.java
│   │   │   ├── RagTraceRunPageRequest.java
│   │   │   ├── SampleQuestionCreateRequest.java
│   │   │   ├── SampleQuestionPageRequest.java
│   │   │   └── SampleQuestionUpdateRequest.java
│   │   └── vo/
│   │       ├── AgentProfileListVO.java
│   │       ├── AgentProfileVO.java
│   │       ├── AgentPromptConfigVO.java
│   │       ├── ConversationMessageVO.java
│   │       ├── ConversationVO.java
│   │       ├── GraphViewVO.java
│   │       ├── IntentNodeTreeVO.java
│   │       ├── QueryTermMappingVO.java
│   │       ├── RagTraceDetailVO.java
│   │       ├── RagTraceNodeVO.java
│   │       ├── RagTraceRunVO.java
│   │       ├── SampleQuestionVO.java
│   │       └── SystemSettingsVO.java
│   ├── core/                                  ← RAG 核心域（11 个子包）
│   │   ├── graph/
│   │   │   ├── GraphEvidence.java
│   │   │   ├── GraphFileSource.java
│   │   │   ├── GraphQueryService.java
│   │   │   └── LightRagClient.java
│   │   ├── guidance/
│   │   │   ├── AmbiguityLLMChecker.java
│   │   │   ├── GuidanceDecision.java
│   │   │   └── IntentGuidanceService.java
│   │   ├── intent/
│   │   │   ├── DefaultIntentClassifier.java
│   │   │   ├── IntentClassifier.java
│   │   │   ├── IntentNode.java
│   │   │   ├── IntentNodeRegistry.java
│   │   │   ├── IntentResolver.java
│   │   │   ├── IntentTreeCacheManager.java
│   │   │   ├── IntentTreeFactory.java
│   │   │   ├── NodeScore.java
│   │   │   └── NodeScoreFilters.java
│   │   ├── keyword/
│   │   │   ├── EsKeywordIndexService.java
│   │   │   ├── EsKeywordRetrieverService.java
│   │   │   ├── KeywordIndexService.java
│   │   │   └── KeywordRetrieverService.java
│   │   ├── mcp/
│   │   │   ├── DefaultMcpToolRegistry.java
│   │   │   ├── LLMMcpParameterExtractor.java
│   │   │   ├── McpClientAutoConfiguration.java
│   │   │   ├── McpClientProperties.java
│   │   │   ├── McpClientToolExecutor.java
│   │   │   ├── McpExtractionResult.java
│   │   │   ├── McpParameterExtractor.java
│   │   │   ├── McpToolExecutor.java
│   │   │   └── McpToolRegistry.java
│   │   ├── memory/
│   │   │   ├── ConversationMemoryService.java
│   │   │   ├── ConversationMemoryStore.java
│   │   │   ├── ConversationMemorySummaryService.java
│   │   │   ├── DefaultConversationMemoryService.java
│   │   │   ├── JdbcConversationMemoryStore.java
│   │   │   └── JdbcConversationMemorySummaryService.java
│   │   ├── prompt/
│   │   │   ├── AgentPromptCacheManager.java
│   │   │   ├── AgentPromptResolver.java
│   │   │   ├── AgentPromptSlot.java
│   │   │   ├── ContextFormatter.java
│   │   │   ├── DefaultContextFormatter.java
│   │   │   ├── PromptBuildPlan.java
│   │   │   ├── PromptContext.java
│   │   │   ├── PromptPlan.java
│   │   │   ├── PromptScene.java
│   │   │   ├── PromptTemplateLoader.java
│   │   │   ├── PromptTemplateUtils.java
│   │   │   └── RAGPromptService.java
│   │   ├── retrieval/
│   │   │   ├── KnowledgeRetrievalResult.java
│   │   │   ├── MultiChannelRetrievalEngine.java
│   │   │   ├── RetrievalBudget.java
│   │   │   ├── RetrievalEngine.java
│   │   │   ├── RetrieveRequest.java
│   │   │   ├── channel/
│   │   │   │   ├── ChunkRanking.java
│   │   │   │   ├── GraphSearchChannel.java
│   │   │   │   ├── KbCollectionProvider.java
│   │   │   │   ├── KeywordSearchChannel.java
│   │   │   │   ├── RetrievalScope.java
│   │   │   │   ├── RetrievalScopeResolver.java
│   │   │   │   ├── ScopeQuota.java
│   │   │   │   ├── SearchChannel.java
│   │   │   │   ├── SearchChannelResult.java
│   │   │   │   ├── SearchChannelType.java
│   │   │   │   ├── SearchContext.java
│   │   │   │   ├── VectorSearchChannel.java
│   │   │   │   └── WebSearchChannel.java
│   │   │   └── postprocessor/
│   │   │       ├── ChannelAttribution.java
│   │   │       ├── DeduplicationPostProcessor.java
│   │   │       ├── FusionPostProcessor.java
│   │   │       ├── MetadataEnrichmentPostProcessor.java
│   │   │       ├── RerankPostProcessor.java
│   │   │       └── SearchResultPostProcessor.java
│   │   ├── rewrite/
│   │   │   ├── MultiQuestionRewriteService.java
│   │   │   ├── QueryRewriteService.java
│   │   │   ├── QueryTermMappingCacheManager.java
│   │   │   ├── QueryTermMappingService.java
│   │   │   ├── QueryTermMappingUtil.java
│   │   │   └── RewriteResult.java
│   │   ├── source/
│   │   │   ├── CitationContextEnricher.java
│   │   │   ├── CitationMarkup.java
│   │   │   ├── GroundingChunksAssembler.java
│   │   │   └── SourcesAssembler.java
│   │   ├── storage/
│   │   │   ├── ObjectStorageClient.java
│   │   │   ├── OssObjectStorageClient.java
│   │   │   └── S3ObjectStorageClient.java
│   │   └── vector/
│   │       ├── MilvusVectorRetrieverService.java
│   │       ├── MilvusVectorStoreAdmin.java
│   │       ├── MilvusVectorStoreService.java
│   │       ├── PgVectorRetrieverService.java
│   │       ├── PgVectorStoreAdmin.java
│   │       ├── PgVectorStoreService.java
│   │       ├── VectorRetrieverService.java
│   │       ├── VectorSpaceId.java
│   │       ├── VectorSpaceSpec.java
│   │       ├── VectorStoreAdmin.java
│   │       ├── VectorStoreService.java
│   │       ├── decorator/  (GraphSyncingVectorStoreService.java, KeywordSyncingVectorStoreService.java)
│   │       ├── sink/       (VectorChunkSink.java)
│   │       └── strategy/   (CollectionParallelRetriever.java)
│   ├── dao/entity/
│   │   ├── AgentProfileDO.java
│   │   ├── AgentPromptDO.java
│   │   ├── ConversationDO.java
│   │   ├── ConversationMessageDO.java
│   │   ├── ConversationSummaryDO.java
│   │   ├── IntentNodeDO.java
│   │   ├── MessageFeedbackDO.java
│   │   ├── QueryTermMappingDO.java
│   │   ├── RagTraceNodeDO.java
│   │   ├── RagTraceRunDO.java
│   │   └── SampleQuestionDO.java
│   ├── dao/mapper/
│   │   ├── AgentProfileMapper.java
│   │   ├── AgentPromptMapper.java
│   │   ├── ConversationMapper.java
│   │   ├── ConversationMessageMapper.java
│   │   ├── ConversationSummaryMapper.java
│   │   ├── IntentNodeMapper.java
│   │   ├── MessageFeedbackMapper.java
│   │   ├── QueryTermMappingMapper.java
│   │   ├── RagTraceNodeMapper.java
│   │   ├── RagTraceRunMapper.java
│   │   └── SampleQuestionMapper.java
│   ├── dto/
│   │   ├── CompletionPayload.java
│   │   ├── IntentCandidate.java
│   │   ├── IntentGroup.java
│   │   ├── KbResult.java
│   │   ├── MessageDelta.java
│   │   ├── MetaPayload.java
│   │   ├── RecommendedQuestionsPayload.java
│   │   ├── RetrievalContext.java
│   │   ├── StoredFileDTO.java
│   │   └── SubQuestionIntent.java
│   ├── enums/
│   │   ├── ConversationMessageOrder.java
│   │   ├── IntentKind.java
│   │   ├── IntentLevel.java
│   │   └── SSEEventType.java
│   ├── eval/
│   │   ├── EvalController.java
│   │   ├── EvalProperties.java
│   │   └── EvalResponse.java
│   ├── mq/
│   │   ├── MessageFeedbackConsumer.java
│   │   └── event/  (MessageFeedbackEvent.java)
│   ├── service/
│   │   ├── AgentProfileAdminService.java
│   │   ├── ConversationGroupService.java
│   │   ├── ConversationMessageService.java
│   │   ├── ConversationService.java
│   │   ├── FileStorageService.java
│   │   ├── MessageFeedbackService.java
│   │   ├── QueryTermMappingAdminService.java
│   │   ├── RAGChatService.java
│   │   ├── RagTraceQueryService.java
│   │   ├── RagTraceRecordService.java
│   │   ├── RecommendedQuestionService.java
│   │   ├── SampleQuestionService.java
│   │   ├── bo/     (ConversationCreateBO.java, ConversationMessageBO.java, ConversationSummaryBO.java)
│   │   ├── handler/ (StreamCallbackFactory.java, StreamChatEventHandler.java, StreamChatHandlerParams.java, StreamTaskManager.java)
│   │   ├── impl/
│   │   │   ├── AgentProfileAdminServiceImpl.java
│   │   │   ├── ConversationGroupServiceImpl.java
│   │   │   ├── ConversationMessageServiceImpl.java
│   │   │   ├── ConversationServiceImpl.java
│   │   │   ├── ConversationTitleGenerator.java
│   │   │   ├── DefaultFileStorageService.java
│   │   │   ├── MessageFeedbackServiceImpl.java
│   │   │   ├── QueryTermMappingAdminServiceImpl.java
│   │   │   ├── RAGChatServiceImpl.java
│   │   │   ├── RagTraceQueryServiceImpl.java
│   │   │   ├── RagTraceRecordServiceImpl.java
│   │   │   ├── RecommendedQuestionGenerator.java
│   │   │   ├── RecommendedQuestionServiceImpl.java
│   │   │   └── SampleQuestionServiceImpl.java
│   │   ├── pipeline/ (StreamChatContext.java, StreamChatPipeline.java)
│   │   └── ratelimit/ (ChatQueueLimiter.java, FairDistributedRateLimiter.java)
│   ├── trace/
│   │   ├── RagStreamTraceSupportImpl.java
│   │   └── StreamChatTraceRunner.java
│   └── util/
│       └── DisplayType.java
├── user/                                      ← 用户与认证（Sa-Token）
│   ├── config/
│   │   ├── SaTokenConfig.java
│   │   ├── SaTokenStpInterfaceImpl.java
│   │   └── UserContextInterceptor.java
│   ├── controller/
│   │   ├── AuthController.java
│   │   ├── UserController.java
│   │   ├── request/ (ChangePasswordRequest.java, LoginRequest.java, UserCreateRequest.java, UserPageRequest.java, UserUpdateRequest.java)
│   │   └── vo/      (CurrentUserVO.java, LoginVO.java, UserVO.java)
│   ├── dao/entity/  (UserDO.java)
│   ├── dao/mapper/  (UserMapper.java)
│   ├── enums/       (UserRole.java)
│   └── service/     (AuthService.java, UserService.java, impl/ (AuthServiceImpl.java, UserServiceImpl.java))
└── （bootstrap 其余资源见 §5）
```

bootstrap 测试源码（`src/test/java/com/zhixing`，测试矩阵随实现逐轨补齐）：`core/chunk/ChunkingFixtureTest`、`core/parser/mineru/MinerUPdfUploadFlowTest`、`infra/chat/RoutingLLMServiceHalfOpenRecoveryTest`、`infra/model/ChatTierConfigValidatorTest`、`infra/model/ModelSelectorTest`、`infra/config/InfraAiConfigurationTest`、`ingestion/dao/mapper/IngestionPipelineNodeMapperTest`、`ingestion/engine/ConditionEvaluatorTest`、`ingestion/engine/IngestionEngineTest`、`ingestion/service/impl/IngestionPipelineServiceImplTest`、`ingestion/service/impl/IngestionTaskServiceImplTest`、`knowledge/handler/RemoteFileFetcherTest`、`knowledge/schedule/ScheduleRefreshProcessorTest`、`knowledge/support/IngestionSpecCodecTest`、`rag/config/SearchChannelPropertiesTest`、`rag/core/graph/GraphFileSourceTest`、`rag/core/graph/LightRagClientTest`、`rag/core/intent/DefaultIntentClassifierTest`、`rag/core/intent/IntentNodeJsonTest`、`rag/core/memory/JdbcConversationMemorySummaryServiceTest`、`rag/core/prompt/AgentPromptResolverTest`、`rag/core/prompt/DefaultContextFormatterTest`、`rag/core/prompt/RAGPromptServiceTest`、`rag/core/retrieval/channel/{ChunkRankingTest, GraphSearchChannelTest, KeywordSearchChannelTest, RetrievalScopeResolverTest, ScopeQuotaTest, VectorSearchChannelTest, WebSearchChannelLiveTest, WebSearchChannelTest}`、`rag/core/retrieval/{MultiChannelRetrievalEngineTest, postprocessor/DeduplicationPostProcessorTest, RetrievalEngineTest}`、`rag/core/source/{CitationContextEnricherTest, CitationMarkupTest}`、`rag/core/vector/{PgVectorRetrieverServiceTest, strategy/CollectionParallelRetrieverTest}`、`rag/embedding/SiliconFlowEmbeddingServiceTests`、`rag/rewrite/{MultiQuestionRewriteServiceTests, QueryRewriteTests}`、`rag/service/impl/ConversationMessageServiceImplOrderTest`、`rag/service/pipeline/StreamChatPipelineTest`、`rag/service/ratelimit/ChatQueueLimiterTest`、`ZhixingCoreApplicationTests`、`service/ConversationMessageServiceTests`、`vector/MilvusCollectionTests`。

### 3.2 zhixing-framework（通用框架层，13 个包）

包树与全部公开签名见 [framework-api.md](./framework-api.md)（契约 5），此处不重复。

### 3.3 zhixing-infra-ai（AI 基础设施层）

```
com/zhixing/infra/
├── chat/        AbstractOpenAIStyleChatClient.java, AIHubMixChatClient.java, BaiLianChatClient.java,
│               ChatClient.java, DeepSeekChatClient.java, ForwardingStreamCallback.java,
│               LlmFirstPacketProbe.java, LLMService.java, OllamaChatClient.java,
│               OpenAIStyleSseParser.java, ProbeStreamBridge.java, RoutingLLMService.java,
│               SiliconFlowChatClient.java, StreamAsyncExecutor.java, StreamCallback.java,
│               StreamCancellationHandle.java, StreamCancellationHandles.java,
│               StreamSpanCallback.java, ZhipuChatClient.java
├── config/      AIModelProperties.java           ← 绑定 ai.* 全部配置（providers/selection/stream/chat/embedding/rerank/vlm）
├── embedding/   AbstractOpenAIStyleEmbeddingClient.java, AIHubMixEmbeddingClient.java, EmbeddingClient.java,
│               EmbeddingService.java, OllamaEmbeddingClient.java, RoutingEmbeddingService.java, SiliconFlowEmbeddingClient.java
├── enums/       ModelCapability.java, ModelProvider.java, Tier.java
├── http/        HttpMediaTypes.java, HttpResponseHelper.java, ModelClientErrorType.java, ModelClientException.java, ModelUrlResolver.java
├── model/       ChatTierConfigValidator.java, ModelCaller.java, ModelHealthStore.java,
│               ModelRoutingExecutor.java, ModelSelector.java, ModelTarget.java
├── rerank/      BaiLianRerankClient.java, NoopRerankClient.java, RerankClient.java, RerankService.java, RoutingRerankService.java
├── token/       HeuristicTokenCounterService.java, TokenCounterService.java
├── util/        LLMResponseCleaner.java, LogSafe.java
└── vlm/         RoutingVlmService.java, VlmService.java
```

- 测试：`infra/chat/OpenAIStyleSseParserTest`
- 注：bootstrap 侧 `com.zhixing.infra.config.InfraAiConfiguration`（§3.1）为 infra-ai 的 Spring 装配层（v1.1.4 裁决，ST-5 交付）；infra-ai 模块本身保持无 Spring 装配类

### 3.4 zhixing-mcp-server（独立工具服务）

```
com/zhixing/mcp/
├── McpServerApplication.java     ← 启动类，仅 @SpringBootApplication
├── config/
│   └── McpServerConfig.java      ← HttpServletStreamableServerTransportProvider Bean；
│                                   ServletRegistrationBean 注册到路径 /mcp；
│                                   McpSyncServer：serverInfo("zhixing-mcp-server", "0.0.1")，
│                                   汇集容器内全部 McpServerFeatures.SyncToolSpecification
└── executor/
    ├── SalesMcpExecutor.java        （工具 ID：sales_query）
    ├── TicketMcpExecutor.java       （工具 ID：ticket_query）
    ├── WeatherMcpExecutor.java      （工具 ID：weather_query）
    └── YouComSearchMcpExecutor.java （工具 ID：youcom_search）
```

- 测试：`mcp/executor/YouComSearchMcpExecutorTest`、`mcp/executor/YouComSearchMcpExecutorLiveTest`
- 资源：`application.yml`（见 [config.md](./config.md)）

## 4. 启动类注解清单与 MapperScan

**主应用启动类** `com.zhixing.ZhixingApplication`（main 方法 `SpringApplication.run(ZhixingApplication.class, args)`），注解全集：

```java
@SpringBootApplication
@EnableScheduling
@EnableLogRecord(tenant = "zhixing", proxyTargetClass = true)   // bizlog-sdk：com.mzt.logapi.starter.annotation.EnableLogRecord
@MapperScan(basePackages = {
        "com.zhixing.rag.dao.mapper",
        "com.zhixing.ingestion.dao.mapper",
        "com.zhixing.knowledge.dao.mapper",
        "com.zhixing.user.dao.mapper",
        "com.zhixing.audit.dao.mapper"
})
public class ZhixingApplication { ... }
```

- `@MapperScan` 共 5 个 mapper 包路径：`com.zhixing.rag.dao.mapper`、`com.zhixing.ingestion.dao.mapper`、`com.zhixing.knowledge.dao.mapper`、`com.zhixing.user.dao.mapper`、`com.zhixing.audit.dao.mapper`（并行开发契约，不得改动）
- 工具服务启动类 `com.zhixing.mcp.McpServerApplication`：仅 `@SpringBootApplication`

## 5. 资源文件清单

### 5.1 仓库根 `resources/`（模块外共享资源）

```
resources/
├── format/copyright.txt        ← spotless 许可证头（见 §2.1）
└── database/                   ← 数据库脚本（v1.1 明确落位：仓库根，非 bootstrap/src；schema.md §1 执行规则的相对根）
    ├── schema_pg.sql
    ├── init_data_pg.sql
    └── upgrades/v1.1.0/（9 个增量脚本）
```

### 5.2 zhixing-bootstrap 资源文件清单（`src/main/resources`）

```
application.yaml                                          ← 主配置（见 config.md）
lua/queue_claim_atomic.lua                                ← 公平队列原子出队 Lua（配合 FairDistributedRateLimiter）
META-INF/spring.factories                                 ← 注册：
    EnvironmentPostProcessor = com.zhixing.rag.config.validation.RetrievalConfigEnvironmentPostProcessor
    FailureAnalyzer        = com.zhixing.rag.config.validation.RetrievalConfigFailureAnalyzer
META-INF/additional-spring-configuration-metadata.json    ← 补充元数据：属性 rag.vector.type（java.lang.String）
prompt/
├── answer-citation-rules.st          ← 回答行内引用规则
├── context-format.st                 ← 检索资料上下文格式化
├── conversation-title.st             ← 会话标题生成
├── guidance-ambiguity-check.st       ← 指引歧义检测
├── guidance-prompt.st                ← 意图引导
├── intent-classifier.st              ← 意图分类
├── mcp-parameter-extract.st          ← MCP 参数抽取（系统）
├── mcp-parameter-extract-user.st     ← MCP 参数抽取（用户）
├── user-question-rewrite.st          ← 问题改写
└── buckup/                            ← 历史版本留存（目录名保持原样，含历史遗留拼写）
    ├── answer-chat-kb-bitmall.st
    └── answer-chat-kb-bitmall-v2.st
```

## 6. 前端工程结构（frontend/，独立仓库）

### 6.1 工程与构建

- 工程：`zhixing-frontend`（package name），private，version 0.1.0，`"type": "module"`
- scripts：`dev=vite`、`build=vite build`、`preview=vite preview`、`lint=eslint . --ext .ts,.tsx --max-warnings 0`、`format=prettier --write .`
- vite.config.ts：插件 `@vitejs/plugin-react`；别名 `@` → `./src`；dev server `host 127.0.0.1`、`port 5173`；proxy：`"/api"` → `target http://localhost:9090`，`changeOrigin: true`，`secure: false`
- 其他配置：tailwind.config.cjs、postcss.config.cjs、components.json（shadcn/ui）、tsconfig.json/app/node、.eslintrc.cjs、.prettierrc/.prettierignore

### 6.2 依赖清单（dependencies，名称+版本）

| 依赖 | 版本 | 依赖 | 版本 |
|---|---|---|---|
| @antv/g6 | ^5.1.1 | axios | ^1.7.5 |
| @hookform/resolvers | ^5.2.2 | class-variance-authority | ^0.7.0 |
| @js-preview/excel | ^1.7.14 | clsx | ^2.1.1 |
| @radix-ui/react-alert-dialog | ^1.1.15 | date-fns | ^3.6.0 |
| @radix-ui/react-avatar | ^1.0.4 | docx-preview | ^0.3.7 |
| @radix-ui/react-checkbox | ^1.0.4 | lucide-react | ^0.453.0 |
| @radix-ui/react-dialog | ^1.1.15 | pdfjs-dist | ^4.10.38 |
| @radix-ui/react-dropdown-menu | ^2.1.1 | react | ^18.3.1 |
| @radix-ui/react-label | ^2.1.8 | react-dom | ^18.3.1 |
| @radix-ui/react-progress | ^1.1.8 | react-dropzone | ^14.3.8 |
| @radix-ui/react-select | ^2.2.6 | react-hook-form | ^7.71.1 |
| @radix-ui/react-separator | ^1.1.8 | react-markdown | ^9.0.1 |
| @radix-ui/react-slot | ^1.2.4 | react-router-dom | ^6.26.2 |
| @radix-ui/react-tabs | ^1.1.13 | react-syntax-highlighter | ^15.5.0 |
| @radix-ui/react-tooltip | ^1.2.8 | react-virtuoso | ^4.9.2 |
| @tanstack/react-table | ^8.21.3 | recharts | ^3.7.0 |
| rehype-raw | ^7.0.0 | rehype-sanitize | ^6.0.0 |
| remark-cjk-friendly | ^2.1.0 | remark-gfm | ^4.0.0 |
| sonner | ^1.5.0 | tailwind-merge | ^2.5.2 |
| zod | ^4.3.6 | zustand | ^4.5.5 |

devDependencies：@tailwindcss/typography ^0.5.13、@types/node ^22.5.5、@types/react ^18.3.5、@types/react-dom ^18.3.0、@types/react-syntax-highlighter ^15.5.13、@typescript-eslint/eslint-plugin ^7.18.0、@typescript-eslint/parser ^7.18.0、@vitejs/plugin-react ^4.3.1、autoprefixer ^10.4.20、eslint ^8.57.0、eslint-config-prettier ^9.1.0、eslint-plugin-react ^7.36.1、eslint-plugin-react-hooks ^4.6.2、eslint-plugin-react-refresh ^0.4.12、postcss ^8.4.41、prettier ^3.3.3、tailwindcss ^3.4.10、typescript ^5.5.4、vite ^5.4.3

### 6.3 src 顶层结构

```
frontend/src/
├── App.tsx  main.tsx  router.tsx  vite-env.d.ts
├── components/
│   ├── admin/      AgentAvatar.tsx, AgentModeLabel.tsx, CreateKnowledgeBaseDialog.tsx, SimpleLineChart.tsx, SpreadsheetPreview.tsx
│   ├── chat/       ChatInput.tsx, FeedbackButtons.tsx, MarkdownRenderer.tsx, MessageItem.tsx, MessageList.tsx,
│   │               QuestionRail.tsx, RecommendedQuestions.tsx, RecommendedQuestionsButton.tsx, SourceCitation.tsx,
│   │               SourceIcon.tsx, SourcesButton.tsx, SourcesPanel.tsx, ThinkingIndicator.tsx, ThumbIcons.tsx, WelcomeScreen.tsx
│   ├── common/     Avatar.tsx, ErrorBoundary.tsx, Loading.tsx, Toast.tsx
│   ├── document/   DocumentPreview.tsx, DocxPreview.tsx, PdfPreview.tsx
│   ├── layout/     Header.tsx, MainLayout.tsx, Sidebar.tsx
│   ├── session/    SessionItem.tsx, SessionList.tsx
│   └── ui/         alert-dialog.tsx, badge.tsx, button.tsx, card.tsx, checkbox.tsx, dialog.tsx, dropdown-menu.tsx,
│                   form.tsx, input.tsx, label.tsx, select.tsx, separator.tsx, table.tsx, textarea.tsx, tooltip.tsx
├── hooks/          useAuth.ts, useChat.ts, useStreamResponse.ts
├── lib/            csvToMarkdown.ts, markdownToText.ts, source.ts, utils.ts
├── pages/          （见 6.4）
├── services/       agentProfileService.ts, api.ts, authService.ts, bizChangeLogService.ts, chatService.ts,
│                   dashboardService.ts, ingestionService.ts, intentTreeService.ts, knowledgeGraphService.ts,
│                   knowledgeService.ts, queryTermMappingService.ts, ragTraceService.ts, sampleQuestionService.ts,
│                   sessionService.ts, settingsService.ts, userService.ts
├── stores/         authStore.ts, chatStore.ts, themeStore.ts        （zustand）
├── styles/         globals.css
├── types/          index.ts
└── utils/          error.ts, helpers.ts, storage.ts, time.ts
```

### 6.4 页面清单

顶层页面（`src/pages/`）：`ChatPage.tsx`（/chat 与 /chat/:sessionId）、`LoginPage.tsx`（/login）、`ChangeLogsPage.tsx`（/change-logs）、`DocPreviewPage.tsx`（/preview/doc/:docId）、`NotFoundPage.tsx`（* 通配）。路由守卫：RequireAuth / RequireAdmin（role==="admin"，否则跳 /chat）/ RedirectIfAuth / HomeRedirect。

admin 子页面（`src/pages/admin/`，共 12 个一级菜单入口，展开为 18 条路由）：

| 菜单分组 | 菜单项 | 路由 | 页面组件 |
|---|---|---|---|
| 导航 | Dashboard | /admin/dashboard（index 重定向至此） | dashboard/DashboardPage.tsx |
| 导航 | 智能体管理 | /admin/agents；/admin/agents/:agentId | agents/AgentProfilePage.tsx；agents/AgentPromptPage.tsx |
| 导航 | 知识库管理 | /admin/knowledge；/admin/knowledge/:kbId；/admin/knowledge/:kbId/docs/:docId | knowledge/KnowledgeListPage.tsx；KnowledgeDocumentsPage.tsx；KnowledgeChunksPage.tsx |
| 导航 | 知识图谱 | /admin/knowledge-graph | knowledge-graph/KnowledgeGraphPage.tsx |
| 导航 | 意图管理（子菜单：意图树配置/意图列表） | /admin/intent-tree；/admin/intent-list；/admin/intent-list/:id/edit | intent-tree/IntentTreePage.tsx；IntentListPage.tsx；IntentEditPage.tsx（辅助组件 KnowledgeBaseMultiSelect.tsx） |
| 导航 | 数据通道（子菜单：流水线管理/流水线任务） | /admin/ingestion | ingestion/IngestionPage.tsx |
| 导航 | 关键词映射 | /admin/mappings | query-term-mapping/QueryTermMappingPage.tsx |
| 导航 | 链路追踪 | /admin/traces；/admin/traces/:traceId | traces/RagTracePage.tsx；RagTraceDetailPage.tsx（components/：FilterBar.tsx、PageHeader.tsx、RunsTable.tsx、StatCard.tsx；traceUtils.ts） |
| 导航 | 审计日志 | /admin/change-logs | change-logs/BizChangeLogPage.tsx |
| 设置 | 用户管理 | /admin/users | users/UserListPage.tsx |
| 设置 | 示例问题 | /admin/sample-questions | sample-questions/SampleQuestionPage.tsx |
| 设置 | 系统设置 | /admin/settings | settings/SystemSettingsPage.tsx |

- 布局：`admin/AdminLayout.tsx`（侧边栏标题「知行 AI 管理后台 / Knowledge Console」，导航分组「导航」与「设置」，面包屑含 意图管理/文档管理/分块管理/链路详情/提示词配置/流水线管理/流水线任务）
- 前端环境变量（frontend/.env）：`VITE_API_BASE_URL=/api/zhixing`、`VITE_APP_NAME=知行 智能问答`

## 7. 并发模型与线程池契约（官方课程文章语义，实现必须体现）

按工作负载特征配置 **8 个独立线程池**，队列类型和拒绝策略各不相同，全部用 `TtlExecutors` 包装（确保 UserContext 与 Trace 上下文在异步线程不丢失）：

| # | 线程池用途 | 负载特征 |
|---|---|---|
| 1 | 对话入口 | SSE 长连接持有 |
| 2 | 多路检索 | 四通道并行 fan-out |
| 3 | 内部检索 | 通道内子查询 |
| 4 | 意图分类 | 短平快 LLM 调用 |
| 5 | 记忆摘要 | 后台低优先级 |
| 6 | RAG 上下文组装 | 检索后组装 |
| 7 | MCP 批量调用 | 外部工具并行 |
| 8 | 模型流式输出 | 长流式回调 |

具体线程数/队列长度/拒绝策略以实现轨道按负载特征给出并在代码注释中说明理由；Bean 装配集中在 `rag/config/ThreadPoolExecutorConfig`。

## 8. 扩展点契约（五大扩展点，实现接口注册 Bean 即自动生效）

| 扩展点 | 接口 | 生效机制 |
|---|---|---|
| 新增检索通道 | `SearchChannel` | 注册为 Spring Bean，被多通道检索引擎自动发现 |
| 新增后处理器 | `SearchResultPostProcessor` | 自动加入后处理责任链 |
| 新增 MCP 工具 | `McpToolExecutor` | 自动被 `DefaultMcpToolRegistry` 发现 |
| 新增入库节点 | `IngestionNode` | 可插入 Pipeline 任意位置 |
| 新增模型供应商 | `ChatClient`（infra-ai 层） | 配置候选列表即可参与路由 |

## 9. 设计模式落位契约（官方课程文章语义）

| 设计模式 | 应用场景 | 解决的问题 |
|---|---|---|
| 策略模式 | SearchChannel、PostProcessor、McpToolExecutor | 检索通道、后处理器、MCP 工具可插拔替换 |
| 工厂模式 | IntentTreeFactory、StreamCallbackFactory | 复杂对象的创建逻辑集中管理 |
| 注册表模式 | McpToolRegistry（DefaultMcpToolRegistry）、IntentNodeRegistry | 组件自动发现与注册，新增工具零配置 |
| 模板方法 | IngestionNode 基类 | 入库节点统一执行流程，子类只关注核心逻辑 |
| 装饰器模式 | ProbeBufferingCallback（infra-ai 首包探测） | 在不修改原有回调的前提下增加首包探测能力 |
| 责任链模式 | 后处理器链、模型降级链 | 多个处理步骤按顺序串联，灵活组合 |
| 观察者模式 | StreamCallback | 流式事件的异步通知 |
| AOP | @RagTraceNode、@ChatRateLimit（ChatRateLimiterConfig） | 链路追踪和限流逻辑与业务代码解耦 |

## 10. agent 态接缝语义（v1.1.2 补；交接轮裁决，台账 §6「ReAct 契约缺口」闭环）

主控已核实参考实现：ReAct 引擎不在其工程范围内（无引擎类、无外部服务 client、无服务地址配置键，聊天链路无档位分支），in-repo 资产为「展示级双态接缝」。知行同构交付，语义冻结如下：

1. **双态枚举与绑定**：`rag/config/OrchestrationMode`（WORKFLOW / AGENT；`of(String)` 大小写不敏感解析，非法值回落 WORKFLOW）；`rag/config/OrchestrationProperties` 绑定 `zhixing.engine.type`（默认 `workflow`，见 config.md §7.1）。
2. **AGENT 档位为展示级接缝**：无引擎类、无外部 ReAct 服务 client、无服务地址配置键；`/rag/v3/chat` 链路（RAGChatController → StreamChatPipeline）**无运行时分支**——配置为 agent 时仍执行同一套 WORKFLOW 编排管线，聊天系统提示词固定取 `AgentPromptSlot.SYSTEM_CHAT`。
3. **档位的实际作用面（全部为展示/管理）**：① `AgentProfileAdminService(Impl)` 按档位统计各档案 effective / inactive 槽位数（控制台展示）；② `RAGSettingsController` 系统设置页只读展示档位名；③ `AgentPromptSlot` 七槽位以 `group`（WorkFlow 专属 / Agent 专属 / 通用）+ `effectiveModes` + `inactiveReason` 声明各档位生效性与不生效原因（AGENT_MAIN 为 Agent 专属，WorkFlow 档展示为不生效）。
4. **AGENT_MAIN 槽位**：无种子记录（schema.md §5.2）、无运行时消费点；`AgentPromptResolver.resolve` 两级覆盖（内置 builtin 档案槽位为基线，激活 active 档案非空值覆盖）后缺失回落空串——该槽位为外部 ReAct 引擎预留，本期不落地引擎。
5. **窗口 8 施工范围**（车道表归属不变）：agent 域 = 档案/提示词管理八端点（endpoints.md §4）+ 上述展示级接缝类 + `admin/**` + `audit/**`。ReAct 引擎本体 Out of Scope（与 spec 衔接：需求出现时另立 spec，主控先补契约再开窗口）。

> 状态：已冻结 v1.1.5（v1.1.5 变更：§3.0 车道映射表第二波修订——文件存储服务三件与文档来源请求类归存储补遗、示例问题全套暂划窗口 8、审计埋点跨包例外、提示词装配包为窗口 7 前置；v1.1.4 变更：bootstrap `infra/config/InfraAiConfiguration.java` 跨包例外，§3.0/§3.1/§3.3）。变更须经主控仲裁后更新版本号并广播全部轨道。
