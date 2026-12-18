# 知行契约索引（docs/contracts/）

> 本目录是多会话并行重建工程的**唯一事实源**。全部轨道窗口只读契约、按契约施工；契约有误或有缺口时报主控仲裁，禁止自行修改。
> 零关键词纪律：本目录全部内容为知行自述规格，不出现任何外部项目名称；描述实现语义时以「官方课程文章」「参考实现」等中性表述指代上游。
> 版本规则：每份契约头部带版本号（以各文件头部为准）；变更须经主控仲裁，更新版本号并广播全部轨道。

## 契约清单

| # | 契约 | 行数 | 管什么 | 最依赖它的轨道 |
|---|---|---|---|---|
| 1 | [structure.md](./structure.md) | 959 | 模块拓扑与依赖方向、聚合根 POM 全量配置、每模块完整包树（类名清单）、启动类与 5 包 MapperScan、bootstrap 资源清单、前端工程结构与 18 条路由、8 线程池并发模型、五大扩展点、设计模式落位、agent 态展示级接缝语义（§10） | 全部（认领车道） |
| 2 | [schema.md](./schema.md) | 2177 | 24 张表 DDL 逐字（含 HNSW/GIN/唯一约束/全部注释）、执行顺序规则、实体映射约定（雪花 ASSIGN_ID/逻辑删除/TypeHandler/autoResultMap）、向量表 JdbcTemplate 直写约定（?::vector/L2 归一化/hnsw 调参）、种子数据（admin+内置智能体+6 条提示词槽位）、9 个增量脚本、附录 A 六条种子提示词 `$prompt$` 全文 | 存储与摄取、认证、RAG 主链路 |
| 3 | [endpoints.md](./endpoints.md) | 617 | 全部 HTTP 端点逐字段规格：统一 Result 协议与 7 类 Result 例外、错误码与全局异常翻译表、鉴权拦截器链与白名单、demo 模式语义、幂等注解使用点、分页形态、12 个业务域全部端点（方法/路径/入参/出参/鉴权） | 全部后端、前端 |
| 4 | [sse-protocol.md](./sse-protocol.md) | 205 | 流式问答事件协议：请求定义与幂等、6 事件全集与逐字段载荷、5 种事件顺序状态机（正常/引导/取消/限流拒绝/demo 拒绝）+ 错误流、终态规则表、前端解析器/重试/取消约定、9 条施工验收要点 | RAG 主链路、前端 |
| 5 | [framework-api.md](./framework-api.md) | 1107 | framework 模块全部 40 个公开类/接口/注解/枚举的逐字签名（Result/错误码全集 15 条/异常家族/UserContext/双幂等切面行为契约/雪花 Lua 全文/RocketMQ 事务消息含回查载荷双路径 v1.0.2/Trace 三 TTL/SseEmitterSender）、依赖坐标、测试资产断言 | infra-ai、存储与摄取、认证（接口先行 stub 依据） |
| 6 | [config.md](./config.md) | 565 | application.yaml 全部 key 与默认值（ai.* 供应商/三档 tiers/embedding 1536 维/rag.* 检索漏斗四通道/公平限流/记忆/信号量/调度/MCP）、sa-token、环境变量 11 项、依赖坐标总表、mcp-server 配置、模型路由三态熔断与首包缓冲语义、附录 A queue_claim_atomic.lua 全文 | 全部 |
| 7 | [prompt-templates.md](./prompt-templates.md) | 509 | 附录契约：bootstrap 九个 `.st` 提示词模板逐字全文（加载机制 PromptTemplateLoader、逐消费类映射、`data-zhixing-doc-id` 代码-模板耦合点） | RAG 主链路 |

## 契约间的引用关系

```
structure.md（车道）
  ├─ 引用 framework-api.md（framework 包树不重复，指向签名契约）
  └─ 引用 config.md（资源文件与配置的对应）
schema.md（数据形状）←─ endpoints.md（端点出入参的数据形状）
                        └─ sse-protocol.md（chat 端点的流式协议细节）
config.md（装配参数）←─ 全部轨道的实现装配依据
prompt-templates.md（.st 模板逐字全文）←─ structure.md §5.2 资源清单引用
  注：两套提示词系统互不重叠——.st 是 PromptTemplateLoader 加载的运行时管线模板（意图分类/改写/引用规则等），
  DB t_agent_prompt 槽位（schema.md 附录 A）是控制台可管理的回答人设提示词（AgentPromptResolver 解析）。
```

## 有意偏差白名单（全工程仅五处，新增须主控仲裁登记）

1. **命名空间**：`com.zhixing` / `/api/zhixing` / 审计 tenant `zhixing` / 桶与索引 `zhixing-*`
2. **密码存储**：BCrypt 哈希（种子 admin 的 password 列存哈希值，登录链路全哈希校验）
3. **保留 CI 门禁**
4. **供应商基线**：BaiLian / SiliconFlow / DeepSeek / 智谱 四家（OpenAI 兼容协议）
5. **MQ 事务回查载荷反序列化兜底**（2026-12-17 仲裁，FW-2 R2 裁决）：参考实现 `checkLocalTransaction` 对 payload 直接强转 `MessageWrapper`——rocketmq-spring 2.3.5 真实回查链路 payload 为 JSON 字节，强转必败、回查永远 UNKNOWN 直至 broker 丢弃半消息（数据丢失路径）。知行增加 `byte[] → Gson 反序列化` 兜底（UNKNOWN 保留为最后防线），契约见 framework-api.md §8.4（v1.0.2）；回查链路 body 语义为 JSON 泛型对象，checker 实现者见 §8.3 备注

## 零关键词校验命令

```bash
# 应无输出（userAgent 是 HTTP 标准字段名，属于已知白名单误报）
grep -rn -i "ragent\|nageoffer" docs/contracts/ | grep -v -i "useragent"
```

## 上游语义吸收记录（官方课程文章）

官方课程文章（企业级 RAG 系统设计理念）中的实现语义已吸收进契约，落点：

| 文章语义 | 落点契约 |
|---|---|
| 队列式并发限流（Redis 信号量 + ZSET 排队 + Pub/Sub 唤醒 + Lua 队头原子认领 + 许可自动过期 + 惊群避免 + SSE 推送排队状态） | config.md §6.5 |
| 8 个专用线程池 + TtlExecutors 透传 | structure.md §7 |
| 三态熔断器（CLOSED/OPEN/HALF_OPEN）+ 优先级降级链 | config.md §11 |
| 首包探测缓冲所有事件（切换无脏数据） | sse-protocol.md §7.9 |
| framework 十大横切关注点组织逻辑 | framework-api.md 末节 |
| 五大扩展点（SearchChannel/PostProcessor/McpToolExecutor/IngestionNode/ChatClient） | structure.md §8 |
| 设计模式落位表（策略/工厂/注册表/模板方法/装饰器/责任链/观察者/AOP） | structure.md §9 |

> 注：文章为 v1.0 发布稿（其载 MySQL/20 表/4 万行等数字已过时），契约一律以参考实现当前源码为准，文章仅补「源码看不出 why」的设计语义。
