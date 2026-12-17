# 知行框架模块 framework 公开 API 冻结规格（接口先行 · Stub 开发依据 · v1.0.2）

> 本规格为知行框架模块 `zhixing-framework` 的公开 API 冻结契约。三条下游轨道（infra-ai / 存储与摄取 / 认证与用户）以此为唯一签名依据，所有类名、方法名、参数顺序、泛型、注解逐字冻结，不得增删改名。
> 冻结依据：框架模块逐字通读（40 个 `src/main/java` 类 + 3 个 `src/test/java` 测试类 + `lua/snowflake_init.lua` 脚本全文 + 模块与父 POM）；依赖版本经 Maven 实证解析。

## 0. 模块总则

- **包根**：`com.zhixing.framework`，子包：`convention` / `errorcode` / `exception` / `context` / `idempotent` / `distributedid` / `mq` / `mq.producer` / `trace` / `web` / `cache` / `database` / `config`
- **语言与平台**：Java 17，Spring Boot 3.5.7（spring-boot-dependencies BOM 导入）
- **装配方式**：纯 `@Configuration` + `@Component` 注解装配，模块内**无** `AutoConfiguration.imports`/`spring.factories` 资源；依赖使用方组件扫描 `com.zhixing.framework` 包
- **classpath 资源**：仅 `lua/snowflake_init.lua` 一个非 class 资源
- **Lombok 生成面**：所有标注 `@Data` / `@Getter` / `@Builder` / `@NoArgsConstructor` / `@AllArgsConstructor` / `@RequiredArgsConstructor` / `@Accessors(chain = true)` 的类，其生成的无参/全参/必参构造器、getter/setter（链式 setter 返回 `this`）、builder 方法均视为契约的一部分

---

## 1. 依赖坐标（zhixing-framework/pom.xml 全部依赖）

模块自身声明 13 个依赖（均不写版本，由父 POM `dependencyManagement` / Boot BOM / 传递解析提供版本）：

| 坐标 (groupId:artifactId:version) | 版本来源 |
|---|---|
| `org.springframework.boot:spring-boot-starter-data-redis:3.5.7` | spring-boot-dependencies 3.5.7 BOM |
| `cn.hutool:hutool-all:5.8.37` | 父 POM 显式管理 |
| `com.alibaba:transmittable-thread-local:2.14.5` | 父 POM 显式管理 |
| `org.redisson:redisson-spring-boot-starter:4.0.0` | 父 POM 显式管理 |
| `com.google.guava:guava:33.4.8-jre` | 无显式管理，依赖收集期按传递图谱解析（实证结果） |
| `org.aspectj:aspectjweaver:1.9.24` | Boot BOM |
| `org.springframework.boot:spring-boot-starter-web:3.5.7` | Boot BOM（附带 tomcat-embed-core，`GlobalExceptionHandler` 引用其 `org.apache.tomcat.util.http.fileupload.impl.FileSizeLimitExceededException`） |
| `com.baomidou:mybatis-plus-spring-boot3-starter:3.5.14` | 父 POM 显式管理 |
| `com.baomidou:mybatis-plus-jsqlparser:3.5.14` | 父 POM 显式管理 |
| `cn.dev33:sa-token-spring-boot3-starter:1.43.0` | 父 POM 显式管理 |
| `cn.dev33:sa-token-redis-template:1.43.0` | 父 POM 显式管理 |
| `com.google.code.gson:gson:2.13.2` | Boot BOM |
| `org.apache.rocketmq:rocketmq-spring-boot-starter:2.3.5` | 父 POM 显式管理（传递引入 rocketmq-client 5.3.2 / rocketmq-acl / grpc 系等） |

父 POM 额外注入到所有模块（framework 继承获得）：

| 坐标 | scope |
|---|---|
| `org.springframework.boot:spring-boot-starter:3.5.7` | compile |
| `org.springframework.boot:spring-boot-starter-test:3.5.7` | test |
| `org.projectlombok:lombok:1.18.42` | compile（Boot BOM 管理，注解处理器） |

---

## 2. 包 `com.zhixing.framework.convention`

### 2.1 `Result<T>` — 全局统一返回结果对象

```java
package com.zhixing.framework.convention;

@Data
@Accessors(chain = true)
public class Result<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 5679018624309023727L;

    public static final String SUCCESS_CODE = "0";

    private String code;        // 状态码，"0" 表示成功
    private T data;             // 响应数据，失败时可为 null
    private String message;     // 响应消息
    private String requestId;   // 请求追踪 ID

    public boolean isSuccess() {
        return SUCCESS_CODE.equals(code);
    }
}
```

- **公开字段**：`public static final String SUCCESS_CODE = "0"`；实例字段 `code` / `message` / `data` / `requestId`（private，经 `@Data` 暴露 getter；经 `@Accessors(chain = true)` 暴露链式 setter，如 `public Result<T> setCode(String code)` 返回 `Result<T>`）
- **公开方法**：`public boolean isSuccess()`
- 语义：所有 API 返回的统一包装壳；成功判定码为字符串 `"0"`。

### 2.2 `ChatMessage` — 对话消息实体

```java
package com.zhixing.framework.convention;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessage {

    public enum Role {
        SYSTEM,
        USER,
        ASSISTANT;

        public static Role fromString(String value) { ... } // 不区分大小写匹配；无匹配抛 IllegalArgumentException("无效的角色类型: " + value)
    }

    public enum MessageStatus {
        NORMAL,
        INTERRUPTED,
        REJECTED
    }

    private Role role;                                 // 消息角色
    private String content;                            // 消息文本内容
    private String thinkingContent;                    // 深度思考内容（仅 ASSISTANT）
    private Integer thinkingDuration;                  // 深度思考耗时（秒，仅 ASSISTANT）
    private List<SourceRef> sources;                   // 回答来源（文档级，仅 ASSISTANT）
    private List<GroundingChunk> retrievedChunks;      // 推荐问题 grounding 片段（仅 ASSISTANT，落库不进模型上下文）
    private String replyToMessageId;                   // 当前助手消息对应的用户消息 ID
    private MessageStatus messageStatus = MessageStatus.NORMAL;

    public ChatMessage(Role role, String content);

    public static ChatMessage system(String content);
    public static ChatMessage user(String content);
    public static ChatMessage assistant(String content);
    public static ChatMessage assistant(String content, String thinkingContent);            // 委托三参重载，duration=null
    public static ChatMessage assistant(String content, String thinkingContent, Integer thinkingDuration);
}
```

- 语义：跨厂商通用的一条对话消息抽象；`Role.fromString` 不区分大小写，无法匹配时抛 `IllegalArgumentException`。

### 2.3 `ChatRequest` — 通用大模型请求对象

```java
package com.zhixing.framework.convention;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatRequest {

    @Builder.Default
    private List<ChatMessage> messages = new ArrayList<>();  // 消息序列；prompt 作为额外 user 消息追加

    private Double temperature;    // 采样温度 0~2
    private Double topP;           // nucleus sampling
    private Integer topK;          // top-k 采样
    private Integer maxTokens;     // 最大生成 token 数
    private Boolean thinking;      // 思考模式开关（占坑字段）
    private Boolean enableTools;   // 工具调用开关（预留字段）
}
```

- 语义：统一入参对象；`messages` 经 `@Builder.Default` 初始化为空 `ArrayList`，非空时适配层直接采用。
- Builder 契约：`ChatRequest.builder()` → `builder().messages(...)` / `.temperature(...)` / `.topP(...)` / `.topK(...)` / `.maxTokens(...)` / `.thinking(...)` / `.enableTools(...)` / `.build()`。

### 2.4 `GroundingChunk` — 推荐问题 grounding 片段

```java
package com.zhixing.framework.convention;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GroundingChunk {

    private String docName;   // 文档名称
    private String text;      // 片段全文（追问 grounding 证据）
}
```

- 语义：检索片段按文档取最高分、截断文本后的产物，随 assistant 消息落库，仅用于推荐追问生成 grounding（与 `SourceRef` 职责分离）。

### 2.5 `RetrievedChunk` — RAG 检索命中结果

```java
package com.zhixing.framework.convention;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class RetrievedChunk {

    public static final Comparator<RetrievedChunk> BY_SCORE_DESC =
            (a, b) -> Float.compare(sortScore(b), sortScore(a));   // 相关性降序；null/非有限值（NaN、±Infinity）沉底

    private String id;              // 命中记录唯一标识（向量库 primary key 或文档 id）
    private String text;            // 命中文本内容
    private Float score;            // 命中得分，越大越相关
    private String collectionName;  // 所属知识库 collection（无库来源为 null）
    private String docId;           // 所属文档 ID（元数据富化补齐，未富化为 null）
    private Integer chunkIndex;     // 分块在文档中的序号，从 0 开始（富化补齐）
    private String docName;         // 所属文档名称（富化补齐）
}
```

- 私有静态辅助 `private static float sortScore(RetrievedChunk chunk)`（非公开，列出以冻结排序语义：`score == null || !Float.isFinite(score)` 时取 `Float.NEGATIVE_INFINITY`）。
- 语义：各取数与通道出口共用的唯一排序基准；`BY_SCORE_DESC` 为公开冻结常量，下游截断与 RRF 以该名次为基准。
- Builder 契约：`RetrievedChunk.builder()`（支持 `toBuilder()`）。

### 2.6 `RetrievedChunkKey` — 检索片段去重键工具

```java
package com.zhixing.framework.convention;

public final class RetrievedChunkKey {

    private RetrievedChunkKey() {
    }

    public static String of(RetrievedChunk chunk) {
        return StrUtil.isNotBlank(chunk.getId())
                ? chunk.getId()
                : DigestUtil.sha256Hex(chunk.getText() == null ? "" : chunk.getText());
    }
}
```

- 语义：片段唯一键 — `id` 非空白时直接用 `id`，否则对 `text`（null 视为空串）取 SHA-256 十六进制摘要（Hutool `DigestUtil.sha256Hex`）。

### 2.7 `SourceRef` — 回答来源引用（文档级）

```java
package com.zhixing.framework.convention;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SourceRef {

    private Integer index;      // 来源序号，从 1 开始
    private String docId;       // 文档 ID，用于预览取原文
    private String docName;     // 文档名称，面板标题
    private String sourceType;  // 来源类型 file/url/feishu
    private String fileType;    // 文件类型 md/xlsx/pdf/doc/图片等；网页来源可为 null
    private String url;         // 外部原始链接；url/feishu 有值时 file 为 null
    private String excerpt;     // 摘录：该文档最相关片段的截断文本
}
```

- 语义：SSE 下发、消息落库、前端来源面板与预览共用的文档级来源引用。

---

## 3. 包 `com.zhixing.framework.errorcode`

### 3.1 `IErrorCode` — 错误码接口

```java
package com.zhixing.framework.errorcode;

public interface IErrorCode {

    String code();

    String message();
}
```

- 语义：错误码抽象，由各错误码枚举/类实现。

### 3.2 `BaseErrorCode` — 基础错误码枚举（全集冻结）

```java
package com.zhixing.framework.errorcode;

public enum BaseErrorCode implements IErrorCode {
    ...常量见下表...;

    BaseErrorCode(String code, String message);   // 枚举构造器

    @Override
    public String code();

    @Override
    public String message();
}
```

**编号规则**：遵循 A/B/C 三段式 — `A` 类 = 用户端错误（Client，触发 `ClientException`）、`B` 类 = 系统执行错误（Service，触发 `ServiceException`）、`C` 类 = 第三方服务错误（Remote，触发 `RemoteException`）；码形如 `<类><二级宏观 3 位><三级宏观 3 位>`（如 `A000110`）。

**已定义常量全集（15 个，逐字冻结）**：

| 枚举常量 | code | message |
|---|---|---|
| `CLIENT_ERROR` | `A000001` | 用户端错误 |
| `USER_REGISTER_ERROR` | `A000100` | 用户注册错误 |
| `USER_NAME_VERIFY_ERROR` | `A000110` | 用户名校验失败 |
| `USER_NAME_EXIST_ERROR` | `A000111` | 用户名已存在 |
| `USER_NAME_SENSITIVE_ERROR` | `A000112` | 用户名包含敏感词 |
| `USER_NAME_SPECIAL_CHARACTER_ERROR` | `A000113` | 用户名包含特殊字符 |
| `PASSWORD_VERIFY_ERROR` | `A000120` | 密码校验失败 |
| `PASSWORD_SHORT_ERROR` | `A000121` | 密码长度不够 |
| `PHONE_VERIFY_ERROR` | `A000151` | 手机格式校验失败 |
| `IDEMPOTENT_TOKEN_NULL_ERROR` | `A000200` | 幂等Token为空 |
| `IDEMPOTENT_TOKEN_DELETE_ERROR` | `A000201` | 幂等Token已被使用或失效 |
| `SEARCH_AMOUNT_EXCEEDS_LIMIT` | `A000300` | 查询数据量超过最大限制 |
| `SERVICE_ERROR` | `B000001` | 系统执行出错 |
| `SERVICE_TIMEOUT_ERROR` | `B000100` | 系统执行超时 |
| `REMOTE_ERROR` | `C000001` | 调用第三方服务出错 |

---

## 4. 包 `com.zhixing.framework.exception`

### 4.1 `AbstractException` — 异常家族抽象基类

```java
package com.zhixing.framework.exception;

@Getter
public abstract class AbstractException extends RuntimeException {

    public final String errorCode;

    public final String errorMessage;

    public AbstractException(String message, Throwable throwable, IErrorCode errorCode) {
        super(message, throwable);
        this.errorCode = errorCode.code();
        this.errorMessage = Optional.ofNullable(StringUtils.hasLength(message) ? message : null).orElse(errorCode.message());
    }
}
```

- 公开字段：`public final String errorCode`、`public final String errorMessage`（`@Getter` 生成 `getErrorCode()` / `getErrorMessage()`）。
- 语义：message 空则回落为 `errorCode.message()`。

### 4.2 `ClientException` — 客户端异常

```java
public class ClientException extends AbstractException {

    public ClientException(IErrorCode errorCode);
    public ClientException(String message);                                   // 默认 BaseErrorCode.CLIENT_ERROR
    public ClientException(String message, IErrorCode errorCode);
    public ClientException(String message, Throwable throwable, IErrorCode errorCode);

    @Override
    public String toString();   // "ClientException{code='...',message='...'}"
}
```

### 4.3 `ServiceException` — 服务端运行异常

```java
public class ServiceException extends AbstractException {

    public ServiceException(String message);                                  // 默认 BaseErrorCode.SERVICE_ERROR
    public ServiceException(IErrorCode errorCode);                            // 委托 (null, errorCode)
    public ServiceException(String message, IErrorCode errorCode);
    public ServiceException(String message, Throwable throwable, IErrorCode errorCode);  // message 为 null 时先落 errorCode.message() 再进基类

    @Override
    public String toString();   // "ServiceException{code='...',message='...'}"
}
```

### 4.4 `RemoteException` — 远程服务调用异常

```java
public class RemoteException extends AbstractException {

    public RemoteException(String message);                                   // 默认 BaseErrorCode.REMOTE_ERROR
    public RemoteException(String message, IErrorCode errorCode);
    public RemoteException(String message, Throwable throwable, IErrorCode errorCode);

    @Override
    public String toString();   // "RemoteException{code='...',message='...'}"
}
```

> 注意：四个子类构造器集合如上，逐字冻结（`RemoteException` 无 `(IErrorCode)` 单参重载）。

---

## 5. 包 `com.zhixing.framework.context`

### 5.1 `UserContext` — 用户上下文容器（TTL）

```java
package com.zhixing.framework.context;

public final class UserContext {

    private static final TransmittableThreadLocal<LoginUser> CONTEXT = new TransmittableThreadLocal<>();

    private UserContext() { }   // final 类

    public static void set(LoginUser user);
    public static LoginUser get();
    public static LoginUser requireUser();   // 不存在时抛 new ClientException("未获取到当前登录用户")
    public static String getUserId();        // 未登录返回 null
    public static String getUsername();      // 未登录返回 null
    public static String getRole();          // 未登录返回 null
    public static String getAvatar();        // 未登录返回 null
    public static void clear();              // 移除上下文
    public static boolean hasUser();
}
```

- 语义：基于 `com.alibaba.ttl.TransmittableThreadLocal<LoginUser>` 的线程级登录态容器，TTL 保证线程池透传。

### 5.2 `LoginUser` — 登录用户载荷

```java
package com.zhixing.framework.context;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoginUser {

    private String userId;      // 用户 ID
    private String username;    // 用户名
    private String role;        // 角色（如 admin/user）
    private String avatar;      // 用户头像
}
```

### 5.3 `ApplicationContextHolder` — Spring 上下文持有者

```java
package com.zhixing.framework.context;

@Component
public class ApplicationContextHolder implements ApplicationContextAware {

    private static ApplicationContext CONTEXT;   // private static

    @Override
    public void setApplicationContext(@NonNull ApplicationContext applicationContext) throws BeansException;

    public static <T> T getBean(Class<T> clazz);
    public static Object getBean(String name);
    public static <T> T getBean(String name, Class<T> clazz);
    public static <T> Map<String, T> getBeansOfType(Class<T> clazz);
    public static <A extends Annotation> A findAnnotationOnBean(String beanName, Class<A> annotationType);
    public static ApplicationContext getInstance();
}
```

- 语义：静态门面，供非 Spring 托管类取 Bean；`setApplicationContext` 为实例回调方法（容器启动时静态赋值）。

---

## 6. 包 `com.zhixing.framework.idempotent`

### 6.1 `@IdempotentConsume` — MQ 消费防重注解

```java
package com.zhixing.framework.idempotent;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotentConsume {

    String keyPrefix() default "";     // 防重令牌 Key 前缀

    String key();                      // SpEL 表达式生成的唯一 Key（必填，无默认值）

    long keyTimeout() default 3600L;   // Key 过期时间（秒），默认 1 小时
}
```

### 6.2 `@IdempotentSubmit` — 表单重复提交防重注解

```java
package com.zhixing.framework.idempotent;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface IdempotentSubmit {

    String key() default "";                           // SpEL 唯一 Key，优先级高于默认幂等逻辑

    String message() default "您操作太快，请稍后再试";   // 触发幂等失败时的错误提示
}
```

### 6.3 `IdempotentConsumeStatusEnum` — 消费状态枚举

```java
@RequiredArgsConstructor
public enum IdempotentConsumeStatusEnum {

    CONSUMING("0"),   // 消费中
    CONSUMED("1");    // 已消费

    @Getter
    private final String code;    // 生成 public String getCode()

    public static boolean isError(String consumeStatus);   // 仅当状态 == CONSUMING("0") 时返回 true
}
```

### 6.4 `IdempotentConsumeAspect` — MQ 消费防重切面

```java
package com.zhixing.framework.idempotent;

@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public final class IdempotentConsumeAspect {

    private final StringRedisTemplate stringRedisTemplate;

    public IdempotentConsumeAspect(StringRedisTemplate stringRedisTemplate);   // @RequiredArgsConstructor 单参构造器

    private static final String LUA_SCRIPT = """
            local key = KEYS[1]
            local value = ARGV[1]
            local expire_time_ms = ARGV[2]
            return redis.call('SET', key, value, 'NX', 'GET', 'PX', expire_time_ms)
            """;

    @Around("@annotation(com.zhixing.framework.idempotent.IdempotentConsume)")
    public Object idempotentConsume(ProceedingJoinPoint joinPoint) throws Throwable;

    public static IdempotentConsume getIdempotentConsumeAnnotation(ProceedingJoinPoint joinPoint) throws NoSuchMethodException;
}
```

**行为契约（冻结）**：
1. uniqueKey = `keyPrefix() + SpELUtil.parseKey(key(), method, args)`（直接拼接，无额外包裹前缀）。
2. 执行 Lua `SET key value NX GET PX <keyTimeout 秒转毫秒>`，value = `CONSUMING.getCode()`（"0"）。
3. 若返回值为 `CONSUMING`（`isError == true`）→ 抛 `ServiceException(String.format("消息消费者幂等异常，幂等标识：%s", uniqueKey))`（触发延迟重试）；若返回值为 `CONSUMED`（"1"）→ 直接返回 `null` 跳过。
4. 业务执行成功 → `set(uniqueKey, "1", keyTimeout, TimeUnit.SECONDS)`；执行抛出任意 `Throwable` → `delete(uniqueKey)` 后原样重抛。

### 6.5 `IdempotentSubmitAspect` — 表单防重切面

```java
package com.zhixing.framework.idempotent;

@Aspect
@Component
@RequiredArgsConstructor
public final class IdempotentSubmitAspect {

    private final RedissonClient redissonClient;
    private final Gson gson;   // 初始化为 GsonBuilder + MultipartFile 层级 JsonSerializer（仅序列化 name/originalFilename/contentType/size，不读内容）+ create()

    public IdempotentSubmitAspect(RedissonClient redissonClient);   // 单参构造器（测试亦按此构造）

    @Value("${zhixing.eval.enabled:false}")
    private boolean evalEnabled;   // 为 true 时直接 joinPoint.proceed()，跳过幂等

    @Around("@annotation(com.zhixing.framework.idempotent.IdempotentSubmit)")
    public Object idempotentSubmit(ProceedingJoinPoint joinPoint) throws Throwable;

    public static IdempotentSubmit getIdempotentSubmitAnnotation(ProceedingJoinPoint joinPoint) throws NoSuchMethodException;
}
```

**Redis key 规则（冻结）**：
- 注解 `key()` 非空白：`String.format("idempotent-submit:key:%s", spelKeyValue)`
- 否则默认：`String.format("idempotent-submit:path:%s:currentUserId:%s:md5:%s", servletPath, UserContext.getUserId(), md5Hex(gson.toJson(args) 的 UTF-8 字节))`（`DigestUtil.md5Hex`）

**触发异常类型**：`redissonClient.getLock(lockKey).tryLock()` 失败 → 抛 `ClientException(idempotentSubmit.message())`；业务执行后 finally 中 `lock.unlock()`。

**私有方法（反射可达，测试契约）**：`private String getServletPath()`、`private String getCurrentUserId()`、`private String calcArgsMD5(ProceedingJoinPoint joinPoint)`、`private String buildLockKey(ProceedingJoinPoint joinPoint, IdempotentSubmit idempotentSubmit)`。

### 6.6 `SpELUtil` — SpEL 表达式解析工具

```java
package com.zhixing.framework.idempotent;

public final class SpELUtil {

    public static Object parseKey(String spEl, Method method, Object[] contextObj);
    // 表达式含 "#" 或 "T(" 时走 parse()，否则原样返回 spEl（Object 返回，可能是任意解析值或原字符串）

    public static Object parse(String spEl, Method method, Object[] contextObj);
    // SpelExpressionParser + DefaultParameterNameDiscoverer 按参数名注入变量后求值
}
```

---

## 7. 包 `com.zhixing.framework.distributedid`

### 7.1 `CustomIdentifierGenerator` — MyBatis-Plus 自定义 ID 生成器

```java
package com.zhixing.framework.distributedid;

@Component
public class CustomIdentifierGenerator implements IdentifierGenerator {   // com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator

    @Override
    public Number nextId(Object entity);    // 返回 IdUtil.getSnowflakeNextId()

    @Override
    public String nextUUID(Object entity);  // 返回 IdUtil.getSnowflakeNextIdStr()
}
```

- 语义：以 Hutool 全局 Snowflake 替换 MyBatis-Plus 默认 ID 策略。

### 7.2 `SnowflakeIdInitializer` — 分布式 Snowflake 初始化器

```java
package com.zhixing.framework.distributedid;

@Slf4j
@Component
@RequiredArgsConstructor
public class SnowflakeIdInitializer {

    private final StringRedisTemplate stringRedisTemplate;

    public SnowflakeIdInitializer(StringRedisTemplate stringRedisTemplate);   // 单参构造器

    @SuppressWarnings({"rawtypes", "unchecked"})
    @PostConstruct
    public void init();
}
```

**行为契约**：`@PostConstruct` 时经 `DefaultRedisScript<List>`（`ResourceScriptSource(ClassPathResource("lua/snowflake_init.lua"))`）执行 Lua 得到 `List<Long>`，`result.get(0)` = workerId、`result.get(1)` = datacenterId；列表空或 size != 2 抛 `RuntimeException("从Redis获取WorkerId和DataCenterId失败")`；成功则 `Singleton.put(new Snowflake(workerId, datacenterId))`（Hutool 单例容器，供 `IdUtil.getSnowflakeNextId()` 使用）；任何异常包装为 `RuntimeException("分布式Snowflake初始化失败", e)`。

**Redis Lua 脚本全文（`src/main/resources/lua/snowflake_init.lua`，逐字冻结）**：

```lua
local hashKey = 'snowflake_work_id_key'
local dataCenterIdKey = 'dataCenterId'
local workIdKey = 'workId'

if (redis.call('exists', hashKey) == 0) then
    redis.call('hincrby', hashKey, dataCenterIdKey, 0)
    redis.call('hincrby', hashKey, workIdKey, 0)
    return { 0, 0 }
end

local dataCenterId = tonumber(redis.call('hget', hashKey, dataCenterIdKey))
local workId = tonumber(redis.call('hget', hashKey, workIdKey))

local max = 31
local resultWorkId = 0
local resultDataCenterId = 0

if (dataCenterId == max and workId == max) then
    redis.call('hset', hashKey, dataCenterIdKey, '0')
    redis.call('hset', hashKey, workIdKey, '0')
    resultWorkId = 0
    resultDataCenterId = 0
elseif (workId ~= max) then
    resultWorkId = redis.call('hincrby', hashKey, workIdKey, 1)
    resultDataCenterId = dataCenterId
elseif (dataCenterId ~= max) then
    resultWorkId = 0
    resultDataCenterId = redis.call('hincrby', hashKey, dataCenterIdKey, 1)
    redis.call('hset', hashKey, workIdKey, '0')
end

return { resultWorkId, resultDataCenterId }
```

- 语义：Redis Hash `snowflake_work_id_key` 原子分配 workerId（0~31，先递增）/ datacenterId（0~31，workId 用尽进位），首访初始化返回 `{0,0}`，双双用尽回卷到 `{0,0}`。

---

## 8. 包 `com.zhixing.framework.mq` 与 `com.zhixing.framework.mq.producer`

### 8.1 `MessageWrapper<T>` — 消息体包装器

```java
package com.zhixing.framework.mq;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageWrapper<T> implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String keys;        // 业务 key

    private T body;             // 业务载荷

    @Builder.Default
    private String uuid = UUID.randomUUID().toString();   // 客户端幂等唯一标识

    @Builder.Default
    private Long timestamp = System.currentTimeMillis();  // 消息发送时间
}
```

### 8.2 `MessageQueueProducer` — 消息队列生产者接口

```java
package com.zhixing.framework.mq.producer;

public interface MessageQueueProducer {

    SendResult send(String topic, String keys, String bizDesc, Object body);
    // 同步发送；keys 为空时以 UUID 兜底；返回 RocketMQ SendResult（msgId、sendStatus 等）

    void sendInTransaction(String topic, String keys, String bizDesc, Object body,
                           Consumer<Object> localTransaction);
    // 事务消息：half 消息 → 本地事务（TransactionTemplate 执行，抛异常则 ROLLBACK）→ commit/rollback；
    // 回查依赖按 topic 注册的 TransactionChecker（需提前 DelegatingTransactionListener#registerChecker 注册）
}
```

### 8.3 `TransactionChecker` — 事务回查接口

```java
package com.zhixing.framework.mq.producer;

public interface TransactionChecker {

    boolean check(MessageWrapper<?> message);
    // true = 本地事务已提交（消息投递），false = 已回滚（消息丢弃）；实现必须基于消息内容查 DB，不可依赖内存态。
    // v1.0.2 备注（回查链路 body 语义，checker 实现者必读）：真实回查链路的 body 为 JSON 泛型对象
    // （Map/JsonObject，非原业务类型）——实现按 keys/字段名消费，不得强转回原业务类型
}
```

### 8.4 `DelegatingTransactionListener` — 通用事务消息监听器

```java
package com.zhixing.framework.mq.producer;

@Slf4j
@RocketMQTransactionListener
public class DelegatingTransactionListener implements RocketMQLocalTransactionListener {

    static final String HEADER_TX_ID = "TRANSACTION_CONTEXT_ID";    // 模块级常量（包级可见），生产者据此打 header
    static final String HEADER_TOPIC = "TRANSACTION_TOPIC";

    private final ConcurrentMap<String, Consumer<Object>> localTransactionMap = new ConcurrentHashMap<>();   // per-message，仅当前实例
    private final ConcurrentMap<String, TransactionChecker> checkerMap = new ConcurrentHashMap<>();          // per-topic，全实例共享

    @Autowired
    private PlatformTransactionManager transactionManager;

    public void registerLocalTransaction(String txId, Consumer<Object> localTransaction);

    void unregisterLocalTransaction(String txId);   // 包级可见

    public void registerChecker(String topic, TransactionChecker checker);

    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message message, Object arg);
    // 按 HEADER_TX_ID 取出并 remove 回调；缺失 → ROLLBACK；TransactionTemplate.executeWithoutResult 执行，
    // 成功 → COMMIT，异常 → ROLLBACK

    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message message);
    // 按 HEADER_TOPIC 取 checker；缺失 → ROLLBACK；payload 解析为 MessageWrapper<?> 后 checker.check，
    // true → COMMIT / false → ROLLBACK；解析或 checker 异常 → UNKNOWN。
    // 载荷解析（v1.0.2 修，有意偏差第 5 处——参考实现此处为直接强转，真实回查链路必 ClassCastException，
    // 回查将永远 UNKNOWN 直至 broker 丢弃半消息）：payload 为 MessageWrapper（进程内/单测路径）直接用；
    // 为 byte[]（真实回查路径——rocketmq-spring 2.3.5 回查链路经 convertToSpringMessage 还原的 payload
    // 为消息体 JSON 字节）经 Gson 反序列化为 MessageWrapper<?>（body 为 JSON 泛型对象，见 §8.3 备注）；
    // 两者皆否或反序列化失败 → UNKNOWN
}
```

### 8.5 `RocketMQProducerAdapter` — RocketMQ 生产者实现

```java
package com.zhixing.framework.mq.producer;

@Slf4j
@RequiredArgsConstructor
public class RocketMQProducerAdapter implements MessageQueueProducer {

    private final RocketMQTemplate rocketMQTemplate;
    private final DelegatingTransactionListener transactionListener;

    public RocketMQProducerAdapter(RocketMQTemplate rocketMQTemplate,
                                   DelegatingTransactionListener transactionListener);   // 双参构造器（测试亦按此构造）

    @Override
    public SendResult send(String topic, String keys, String bizDesc, Object body);
    // payload=MessageWrapper(keys,body)，header MessageConst.PROPERTY_KEYS=keys；
    // syncSend 抛出 Throwable 时先 log.error 再原样重抛；成功 log.info 发送结果

    @Override
    public void sendInTransaction(String topic, String keys, String bizDesc, Object body,
                                  Consumer<Object> localTransaction);
    // txId=UUID；先 registerLocalTransaction；消息额外打 HEADER_TX_ID/HEADER_TOPIC；
    // sendMessageInTransaction 抛 Throwable 或 sendStatus != SEND_OK 时 unregisterLocalTransaction(txId)
}
```

---

## 9. 包 `com.zhixing.framework.trace`

### 9.1 `@RagTraceNode` — 链路节点标记注解

```java
package com.zhixing.framework.trace;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RagTraceNode {

    String name() default "";         // 节点名称（展示用）

    String type() default "METHOD";   // 节点类型（分组统计用）
}
```

### 9.2 `RagTraceContext` — Trace 上下文（TTL）

```java
package com.zhixing.framework.trace;

public final class RagTraceContext {

    private RagTraceContext() { }   // final 类，私有构造

    public static String getTraceId();
    public static void setTraceId(String traceId);
    public static String getTaskId();
    public static void setTaskId(String taskId);
    public static int depth();               // NODE_STACK 深度，无栈为 0
    public static String currentNodeId();    // 栈顶 peek，无栈为 null
    public static void pushNode(String nodeId);   // 惰性建栈后 push
    public static void popNode();            // 空栈 no-op；弹出后栈空则移除整个 TTL
    public static void clear();              // 移除 traceId/taskId/nodeStack 三项
}
```

- 语义：三个 `TransmittableThreadLocal`（`TRACE_ID` / `TASK_ID` / `NODE_STACK`）；`NODE_STACK`（`Deque<String>`，ArrayDeque 实现）覆写 `copy(Deque<String> parentValue)` 做深拷贝（`new ArrayDeque<>(parentValue)`），防止并发子任务共用同一 Deque 导致层级串挂。

### 9.3 `RagStreamTraceSupport` — 跨线程 stream 节点 Trace 支持

```java
package com.zhixing.framework.trace;

public interface RagStreamTraceSupport {

    StreamSpan beginStreamNode(String name, String type);
    // 调用线程开 stream 节点：插入 RUNNING 行 + nodeId 压入当前线程 NODE_STACK；
    // 调用线程同步部分结束前须调用 detach() 弹栈，finish 由异步线程触发

    interface StreamSpan {

        void detach();                        // 弹出 nodeId，不 finish

        void finishSuccess();                 // 异步线程 onComplete，CAS 幂等

        void finishError(Throwable error);    // 异步线程 onError，CAS 幂等

        void finishCancelledIfRunning();      // cancel 路径：未 finish 则按取消语义收尾
    }

    StreamSpan NOOP_SPAN = new StreamSpan() {
        @Override public void detach() {}
        @Override public void finishSuccess() {}
        @Override public void finishError(Throwable error) {}
        @Override public void finishCancelledIfRunning() {}
    };   // 关闭 trace 时的全 no-op 空实现常量
}
```

---

## 10. 包 `com.zhixing.framework.web`

### 10.1 `Results` — Result 构造器

```java
package com.zhixing.framework.web;

public final class Results {

    public static Result<Void> success();              // 仅设 code=Result.SUCCESS_CODE
    public static <T> Result<T> success(T data);       // code=SUCCESS_CODE + data
    public static Result<Void> failure();              // code/message 取 BaseErrorCode.SERVICE_ERROR（B000001/系统执行出错）

    static Result<Void> failure(AbstractException abstractException);   // 包级可见；errorCode/errorMessage 为 null 时回落 SERVICE_ERROR
    static Result<Void> failure(String errorCode, String errorMessage); // 包级可见（GlobalExceptionHandler 同包调用）
}
```

- 语义：静态工厂集合；两个 `failure` 重载为包级可见，跨包不可直接调用。

### 10.2 `GlobalExceptionHandler` — 全局异常处理器

```java
package com.zhixing.framework.web;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @Value("${spring.servlet.multipart.max-file-size:50MB}")
    private String maxFileSize;      // 默认 50MB

    @Value("${spring.servlet.multipart.max-request-size:100MB}")
    private String maxRequestSize;   // 默认 100MB

    @SneakyThrows
    @ExceptionHandler(value = MethodArgumentNotValidException.class)
    public Result<Void> validExceptionHandler(HttpServletRequest request, MethodArgumentNotValidException ex);
    // 取第一个 FieldError 的 defaultMessage；返回 Results.failure(BaseErrorCode.CLIENT_ERROR.code(), exceptionStr)

    @ExceptionHandler(value = {AbstractException.class})
    public Result<Void> abstractException(HttpServletRequest request, AbstractException ex);
    // 返回 Results.failure(ex)（包级重载，code/message 来自异常本身）

    @ExceptionHandler(value = NotLoginException.class)
    public Result<Void> notLoginException(HttpServletRequest request, NotLoginException ex);
    // 返回 Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "未登录或登录已过期")

    @ExceptionHandler(value = NotRoleException.class)
    public Result<Void> notRoleException(HttpServletRequest request, NotRoleException ex);
    // 返回 Results.failure(BaseErrorCode.CLIENT_ERROR.code(), "权限不足")

    @ExceptionHandler(value = MaxUploadSizeExceededException.class)
    public Result<Void> maxUploadSizeExceededException(HttpServletRequest request, MaxUploadSizeExceededException ex);
    // cause 链含 IllegalStateException→FileSizeLimitExceededException（单文件超限）时提示 "上传文件大小超过限制，单个文件最大允许 " + maxFileSize；
    // 否则提示 "上传请求大小超过限制，单次请求最大允许 " + maxRequestSize；code 均为 CLIENT_ERROR.code()

    @ExceptionHandler(value = Throwable.class)
    public Result<Void> defaultErrorHandler(HttpServletRequest request, Throwable throwable);
    // 返回 Results.failure()（B000001/系统执行出错）
}
```

- 全部处理器公开签名与返回均为 `public Result<Void>`；`NotLoginException` / `NotRoleException` 来自 sa-token，`FileSizeLimitExceededException` 来自 tomcat-embed-core。

### 10.3 `SseEmitterSender` — SSE 发送器封装

```java
package com.zhixing.framework.web;

@Slf4j
public class SseEmitterSender {

    public SseEmitterSender(SseEmitter emitter);
    // 构造时注册 emitter.onCompletion/onTimeout/onError → closed.set(true)

    public void sendEvent(String eventName, Object data);
    // closed 时静默返回；eventName == null 走 emitter.send(data)，否则 emitter.send(SseEmitter.event().name(eventName).data(data))；
    // 发送异常进入 fail(e)

    public void complete();
    // CAS(closed, false→true) 后 emitter.complete()，幂等只关一次

    public void fail(Throwable throwable);
    // closeWithError(throwable)（CAS 后 emitter.completeWithError）+ log.warn("SSE send failed", throwable)；不再向外抛异常
}
```

- 语义：线程安全 SSE 封装；内部状态 `private final AtomicBoolean closed` 保证连接只关闭一次。

---

## 11. 包 `com.zhixing.framework.cache`

### 11.1 `RedisKeySerializer` — Redis Key 序列化器

```java
package com.zhixing.framework.cache;

@RequiredArgsConstructor
@Component
@ConditionalOnProperty(name = "framework.cache.redis.prefix")
public class RedisKeySerializer implements RedisSerializer<String> {

    @Value("${framework.cache.redis.prefix:}")
    private String keyPrefix;

    @Override
    public byte[] serialize(String key) throws SerializationException;   // 返回 (keyPrefix + key).getBytes()（平台默认字符集）

    @Override
    public String deserialize(byte[] bytes) throws SerializationException; // new String(bytes, StandardCharsets.UTF_8)
}
```

- 装配条件：配置属性 `framework.cache.redis.prefix` 存在时该 `@Component` 才生效；前缀在**序列化方向追加**，反序列化不做前缀剥离。

---

## 12. 包 `com.zhixing.framework.database`

### 12.1 `MyMetaObjectHandler` — MyBatis-Plus 字段自动填充

```java
package com.zhixing.framework.database;

public class MyMetaObjectHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject metaObject);
    // strictInsertFill: "createTime"→new Date() (Date.class)、"updateTime"→new Date() (Date.class)、"deleted"→() -> 0 (Integer.class)

    @Override
    public void updateFill(MetaObject metaObject);
    // setFieldValByName("updateTime", new Date(), metaObject)
}
```

- 语义：逻辑删除字段 `deleted`（Integer，0 未删）与审计字段 `createTime`/`updateTime` 的自动填充器；Bean 由 `DataBaseConfiguration#myMetaObjectHandler` 注册（无类级注解）。

---

## 13. 包 `com.zhixing.framework.config`

### 13.1 `DataBaseConfiguration` — 数据库持久层配置

```java
package com.zhixing.framework.config;

@Configuration
public class DataBaseConfiguration {

    @Bean
    public MybatisPlusInterceptor mybatisPlusInterceptor();
    // new MybatisPlusInterceptor() + addInnerInterceptor(new PaginationInnerInterceptor(DbType.POSTGRE_SQL)) —— 分页 DbType 固定 PostgreSQL

    @Bean
    public MetaObjectHandler myMetaObjectHandler();
    // return new MyMetaObjectHandler()
}
```

- 逻辑删除的全局开关（`mybatis-plus.global-config.db-config.logic-delete-field` 等）由使用方 YAML 配置，模块只冻结 `deleted` 字段填充与 PG 分页插件两个 Bean。

### 13.2 `RocketMQAutoConfiguration` — RocketMQ 装配

```java
package com.zhixing.framework.config;

@Configuration
public class RocketMQAutoConfiguration {

    @Bean
    public DelegatingTransactionListener delegatingTransactionListener();

    @Bean
    public MessageQueueProducer messageQueueProducer(RocketMQTemplate rocketMQTemplate,
                                                     DelegatingTransactionListener transactionListener);
    // return new RocketMQProducerAdapter(rocketMQTemplate, transactionListener)
}
```

### 13.3 `WebAutoConfiguration` — Web 组件装配

```java
package com.zhixing.framework.config;

@Configuration
public class WebAutoConfiguration {

    @Bean
    public GlobalExceptionHandler globalExceptionHandler();
    // return new GlobalExceptionHandler()
}
```

---

## 附录 A. 测试资产（src/test，3 个类，stub 轨道需保证可通过）

| 测试类 | 冻结的行为断言 |
|---|---|
| `com.zhixing.framework.convention.RetrievedChunkKeyTest` | `of()` 优先取 `id`；`id` 缺失/空白时对 `text` 取 `sha256Hex`；id 与 text 均缺时为 `sha256Hex("")` |
| `com.zhixing.framework.idempotent.IdempotentSubmitAspectTest` | `new IdempotentSubmitAspect(RedissonClient)` 单参构造；MultipartFile 参数 MD5 只取元数据（name/originalFilename/contentType/size），相同元数据不同内容 MD5 相同，不同 name MD5 不同 |
| `com.zhixing.framework.mq.producer.RocketMQProducerAdapterTest` | `sendInTransaction` 发送失败或 `sendStatus != SEND_OK` 后 `executeLocalTransaction` 返回 `ROLLBACK` 且本地事务回调未执行 |

## 附录 B. 签名提取核对清单（40 个公开类/接口/注解/枚举）

| 包 | 类 |
|---|---|
| convention (7) | `ChatMessage`、`ChatRequest`、`GroundingChunk`、`Result<T>`、`RetrievedChunk`、`RetrievedChunkKey`、`SourceRef` |
| errorcode (2) | `IErrorCode`、`BaseErrorCode` |
| exception (4) | `AbstractException`、`ClientException`、`ServiceException`、`RemoteException` |
| context (3) | `ApplicationContextHolder`、`LoginUser`、`UserContext` |
| idempotent (6) | `IdempotentConsume`、`IdempotentConsumeAspect`、`IdempotentConsumeStatusEnum`、`IdempotentSubmit`、`IdempotentSubmitAspect`、`SpELUtil` |
| distributedid (2) | `CustomIdentifierGenerator`、`SnowflakeIdInitializer` |
| mq + mq.producer (5) | `MessageWrapper<T>`、`MessageQueueProducer`、`TransactionChecker`、`DelegatingTransactionListener`、`RocketMQProducerAdapter` |
| trace (3) | `RagTraceNode`、`RagTraceContext`、`RagStreamTraceSupport`(+`StreamSpan`) |
| web (3) | `GlobalExceptionHandler`、`Results`、`SseEmitterSender` |
| cache (1) | `RedisKeySerializer` |
| database (1) | `MyMetaObjectHandler` |
| config (3) | `DataBaseConfiguration`、`RocketMQAutoConfiguration`、`WebAutoConfiguration` |

---

## 与官方课程文章的语义补充（设计约束，非签名）

以下语义来自官方课程文章，作为本模块实现时的设计约束（冻结类名不变，语义必须体现）：

1. **framework 十大横切关注点**（23 个类的组织逻辑）：三级异常体系 + 统一异常拦截、双维度幂等（表单 `@IdempotentSubmit` / MQ 消费 `@IdempotentConsume`）、Snowflake 分布式 ID（Redis Lua 分配 workerId）、用户上下文与 Trace 上下文跨线程透传（TTL，`NODE_STACK` 深拷贝防并发串挂）、`SseEmitterSender` 线程安全 SSE 封装（AtomicBoolean 只关一次）、统一响应体与错误码规范。业务模块只需引入依赖和加注解，零样板代码。
2. **设计模式落位**：装饰器/责任链思想体现在异常与幂等切面；模板方法体现在 `MetaObjectHandler` 填充约定；观察者思想体现在事务消息回查接口。各下游轨道实现业务侧模式（策略/注册表/工厂）时与本模块注解、接口协作。

> 状态：已冻结 v1.0.1。变更须经主控仲裁后更新版本号并广播全部轨道。

## 附录 C：编译期实证备注（v1.0.1，签名层预铺时实证）

以下三处为签名层生成时的编译期实证，窗口 1 填实现时直接采用，避免重复踩坑：

1. `ApplicationContextAware` 实际位于 `org.springframework.context` 包（非 aop 包）。
2. rocketmq-spring 2.3.5 的 `RocketMQLocalTransactionListener#checkLocalTransaction` 参数 `Message` 为 **`org.springframework.messaging.Message`**（Spring 消息抽象，非 rocketmq client Message；payload 经 header 取出后强转 `MessageWrapper<?>`，与 §8.4 注释一致）。
3. TTL 2.14.5 的 `TransmittableThreadLocal` 构造可传 `TtlCopier`，`copy(...)` 覆写**必须用 public**（实现自 `TtlCopier` 接口方法）。
4. Hutool `DigestUtil` 位于 `cn.hutool.crypto.digest.DigestUtil`（core 包无此类）。
5. 构建环境：**JDK 17 或 21 可用，禁用 JDK 23**（23 会禁用 classpath 隐式注解处理导致 Lombok 失效）；构建入口统一 `./mvnw`。
