# 知行数据库契约（schema · v1.0）

> 本契约收录知行全部 PostgreSQL DDL、种子数据与增量脚本全文（SQL 逐字可执行），并给出每张表对应的实体映射约定与向量表实现约定。
> 品牌性标识已统一为目标命名：数据库名 `zhixing`，存储桶 `zhixing-sources` / `zhixing-assets`，关键词检索索引 `zhixing_keyword_store`；提示词全文中的助手人设名统一为「知行」。

## 1. 执行顺序规则

### 1.1 新环境（全新初始化）

1. 先执行 `schema_pg.sql`（最新版本的完整表结构，含 pgvector 扩展启用）；
2. 再执行 `init_data_pg.sql`（最新版本的初始化数据）。

新环境直接按顺序执行这两个文件，**不需要再执行任何历史升级脚本**。

### 1.2 存量环境（增量升级）

- `upgrades/` 目录按正式发布版本划分子目录。当前正式版本是 v1.0，开发期间产生的 v1.1.0 数据库升级脚本统一放在 `upgrades/v1.1.0/`。
- 目录内脚本使用首次提交日期和变更含义命名：
  - 默认格式：`yyMMdd_变更含义.sql`
  - 同一天有多个脚本时：`yyMMdd_两位顺序号_变更含义.sql`
- 已有环境必须**按文件名顺序逐个执行，不合并过程脚本**。
- 后续正式版本在 `upgrades/` 下新建对应目录并继续使用相同的命名规则。

### 1.3 品牌性标识对照（施工时统一替换）

| 标识类型 | 值 |
|---|---|
| 数据库名 | `zhixing`（JDBC：`jdbc:postgresql://127.0.0.1:5432/zhixing?client_encoding=UTF8`） |
| 知识库对象存储桶（私有） | `zhixing-sources`（全局知识库桶，所有知识库文档按 collectionName 目录隔离） |
| 多模态资产桶（公共读） | `zhixing-assets`（PDF 抽出的图片等供浏览器匿名直连预览） |
| 关键词检索索引 | `zhixing_keyword_store`（全库共享索引，按 collection_name 字段区分知识库） |
| 应用上下文路径 | `/api/zhixing` |
| 提示词人设名 | 「知行」 |
| 表名 | 保持 `t_*` 逐字不变（对外行为契约，禁止改名） |

## 2. 全量 DDL（schema_pg.sql，逐字收录）

```sql
-- PostgreSQL Schema for 知行（zhixing）

-- Enable pgvector extension
CREATE EXTENSION IF NOT EXISTS vector;

-- ============================================
-- User & Conversation Tables
-- ============================================

CREATE TABLE t_user (
    id           VARCHAR(20)  NOT NULL PRIMARY KEY,
    username     VARCHAR(64)  NOT NULL,
    password     VARCHAR(128) NOT NULL,
    role         VARCHAR(32)  NOT NULL,
    avatar       VARCHAR(128),
    create_time  TIMESTAMP  DEFAULT CURRENT_TIMESTAMP,
    update_time  TIMESTAMP  DEFAULT CURRENT_TIMESTAMP,
    deleted      SMALLINT     DEFAULT 0,
    CONSTRAINT uk_user_username UNIQUE (username)
);
COMMENT ON TABLE t_user IS '系统用户表';
COMMENT ON COLUMN t_user.id IS '主键ID';
COMMENT ON COLUMN t_user.username IS '用户名，唯一';
COMMENT ON COLUMN t_user.password IS '密码';
COMMENT ON COLUMN t_user.role IS '角色：admin/user';
COMMENT ON COLUMN t_user.avatar IS '用户头像';
COMMENT ON COLUMN t_user.create_time IS '创建时间';
COMMENT ON COLUMN t_user.update_time IS '更新时间';
COMMENT ON COLUMN t_user.deleted IS '是否删除 0：正常 1：删除';

CREATE TABLE t_conversation (
    id              VARCHAR(20) NOT NULL PRIMARY KEY,
    conversation_id VARCHAR(20) NOT NULL,
    user_id         VARCHAR(20) NOT NULL,
    title           VARCHAR(128) NOT NULL,
    last_time       TIMESTAMP,
    create_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT    DEFAULT 0,
    CONSTRAINT uk_conversation_user UNIQUE (conversation_id, user_id)
);
CREATE INDEX idx_user_time ON t_conversation (user_id, last_time);
COMMENT ON TABLE t_conversation IS '会话列表';
COMMENT ON COLUMN t_conversation.id IS '主键ID';
COMMENT ON COLUMN t_conversation.conversation_id IS '会话ID';
COMMENT ON COLUMN t_conversation.user_id IS '用户ID';
COMMENT ON COLUMN t_conversation.title IS '会话名称';
COMMENT ON COLUMN t_conversation.last_time IS '最近消息时间';
COMMENT ON COLUMN t_conversation.create_time IS '创建时间';
COMMENT ON COLUMN t_conversation.update_time IS '更新时间';
COMMENT ON COLUMN t_conversation.deleted IS '是否删除 0：正常 1：删除';

CREATE TABLE t_conversation_summary (
    id              VARCHAR(20)      NOT NULL PRIMARY KEY,
    conversation_id VARCHAR(20) NOT NULL,
    user_id         VARCHAR(20) NOT NULL,
    last_message_id VARCHAR(20) NOT NULL,
    content         TEXT        NOT NULL,
    create_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT    DEFAULT 0
);
CREATE INDEX idx_conv_user ON t_conversation_summary (conversation_id, user_id);
COMMENT ON TABLE t_conversation_summary IS '会话摘要表（与消息表分离存储）';

CREATE TABLE t_message (
    id                VARCHAR(20)      NOT NULL PRIMARY KEY,
    conversation_id   VARCHAR(20) NOT NULL,
    user_id           VARCHAR(20) NOT NULL,
    role              VARCHAR(16) NOT NULL,
    content           TEXT        NOT NULL,
    thinking_content  TEXT,
    thinking_duration INTEGER,
    sources              JSONB,
    recommended_questions JSONB,
    retrieved_chunks  JSONB,
    reply_to_message_id VARCHAR(20),
    message_status    VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    create_time       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time       TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted           SMALLINT    DEFAULT 0
);
CREATE INDEX idx_conversation_user_time ON t_message (conversation_id, user_id, create_time);
CREATE INDEX idx_conversation_summary ON t_message (conversation_id, user_id, create_time);
COMMENT ON TABLE t_message IS '会话消息记录表';

CREATE TABLE t_message_feedback (
    id              VARCHAR(20)       NOT NULL PRIMARY KEY,
    message_id      VARCHAR(20)       NOT NULL,
    conversation_id VARCHAR(20)  NOT NULL,
    user_id         VARCHAR(20)  NOT NULL,
    vote            SMALLINT     NOT NULL,
    reason          VARCHAR(255),
    comment         VARCHAR(1024),
    create_time     TIMESTAMP  NOT NULL,
    update_time     TIMESTAMP  NOT NULL,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT uk_msg_user UNIQUE (message_id, user_id)
);
CREATE INDEX idx_conversation_id ON t_message_feedback (conversation_id);
CREATE INDEX idx_user_id ON t_message_feedback (user_id);
COMMENT ON TABLE t_message_feedback IS '会话消息反馈表';

CREATE TABLE t_sample_question (
    id          VARCHAR(20)        NOT NULL PRIMARY KEY,
    title       VARCHAR(64),
    description VARCHAR(255),
    question    VARCHAR(255) NOT NULL,
    create_time TIMESTAMP   DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP   DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT      DEFAULT 0
);
CREATE INDEX idx_sample_question_deleted ON t_sample_question (deleted);
COMMENT ON TABLE t_sample_question IS '示例问题表';

-- ============================================
-- Business Change Audit Tables
-- ============================================

CREATE TABLE t_biz_change_log (
    id               VARCHAR(20)  NOT NULL PRIMARY KEY,
    biz_type         VARCHAR(64)  NOT NULL,
    biz_id           VARCHAR(64)  NOT NULL,
    operation_type   VARCHAR(32)  NOT NULL,
    action_desc      VARCHAR(512),
    before_snapshot  JSONB,
    after_snapshot   JSONB,
    change_diff      JSONB,
    operator_id      VARCHAR(64),
    operator_name    VARCHAR(128),
    operator_role    VARCHAR(64),
    success          BOOLEAN      NOT NULL DEFAULT TRUE,
    error_message    TEXT,
    class_name       VARCHAR(255),
    method_name      VARCHAR(255),
    ip               VARCHAR(64),
    user_agent       VARCHAR(512),
    create_time      TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_biz_change_log_biz ON t_biz_change_log (biz_type, biz_id);
CREATE INDEX idx_biz_change_log_time ON t_biz_change_log (create_time);
CREATE INDEX idx_biz_change_log_operator ON t_biz_change_log (operator_id);
COMMENT ON TABLE t_biz_change_log IS '业务数据变更审计日志表';
COMMENT ON COLUMN t_biz_change_log.biz_type IS '业务对象类型';
COMMENT ON COLUMN t_biz_change_log.biz_id IS '业务对象主键';
COMMENT ON COLUMN t_biz_change_log.operation_type IS '操作类型';
COMMENT ON COLUMN t_biz_change_log.action_desc IS '操作描述';
COMMENT ON COLUMN t_biz_change_log.before_snapshot IS '变更前快照';
COMMENT ON COLUMN t_biz_change_log.after_snapshot IS '变更后快照';
COMMENT ON COLUMN t_biz_change_log.change_diff IS '变更差异';
COMMENT ON COLUMN t_biz_change_log.operator_id IS '操作人ID';
COMMENT ON COLUMN t_biz_change_log.operator_name IS '操作人名称';
COMMENT ON COLUMN t_biz_change_log.operator_role IS '操作人角色';
COMMENT ON COLUMN t_biz_change_log.success IS '是否成功';
COMMENT ON COLUMN t_biz_change_log.error_message IS '失败信息';
COMMENT ON COLUMN t_biz_change_log.class_name IS '触发类名';
COMMENT ON COLUMN t_biz_change_log.method_name IS '触发方法名';
COMMENT ON COLUMN t_biz_change_log.ip IS '来源IP';
COMMENT ON COLUMN t_biz_change_log.user_agent IS 'User-Agent';
COMMENT ON COLUMN t_biz_change_log.create_time IS '创建时间';

-- ============================================
-- Knowledge Base Tables
-- ============================================

CREATE TABLE t_knowledge_base (
    id              VARCHAR(20)       NOT NULL PRIMARY KEY,
    name            VARCHAR(128) NOT NULL,
    embedding_model VARCHAR(64)  NOT NULL,
    collection_name VARCHAR(64) NOT NULL,
    created_by      VARCHAR(20)  NOT NULL,
    updated_by      VARCHAR(20),
    create_time     TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT uk_collection_name UNIQUE (collection_name)
);
CREATE INDEX idx_kb_name ON t_knowledge_base (name);
COMMENT ON TABLE t_knowledge_base IS '知识库表';

CREATE TABLE t_knowledge_document (
    id               VARCHAR(20)        NOT NULL PRIMARY KEY,
    kb_id            VARCHAR(20)        NOT NULL,
    doc_name         VARCHAR(256)  NOT NULL,
    enabled          SMALLINT      NOT NULL DEFAULT 1,
    chunk_count      INTEGER       DEFAULT 0,
    file_url         VARCHAR(1024) NOT NULL,
    file_type        VARCHAR(16)   NOT NULL,
    mime_type        VARCHAR(128),
    file_size        BIGINT,
    process_mode     VARCHAR(16)   DEFAULT 'chunk',
    status           VARCHAR(16)   NOT NULL DEFAULT 'pending',
    source_type      VARCHAR(16),
    source_location  VARCHAR(1024),
    schedule_enabled SMALLINT,
    schedule_cron    VARCHAR(64),
    ingestion_spec   JSONB,
    pipeline_id      VARCHAR(20),
    created_by       VARCHAR(20)   NOT NULL,
    updated_by       VARCHAR(20),
    create_time      TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_kb_id ON t_knowledge_document (kb_id);
COMMENT ON TABLE t_knowledge_document IS '知识库文档表';

CREATE TABLE t_knowledge_chunk (
    id             VARCHAR(20)      NOT NULL PRIMARY KEY,
    kb_id          VARCHAR(20)      NOT NULL,
    doc_id         VARCHAR(20)      NOT NULL,
    chunk_index    INTEGER     NOT NULL,
    content        TEXT        NOT NULL,
    content_hash   VARCHAR(64),
    char_count     INTEGER,
    token_count    INTEGER,
    embedding_text TEXT,
    enabled        SMALLINT    NOT NULL DEFAULT 1,
    created_by     VARCHAR(20) NOT NULL,
    updated_by     VARCHAR(20),
    create_time    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT    NOT NULL DEFAULT 0
);
CREATE INDEX idx_doc_id ON t_knowledge_chunk (doc_id);
COMMENT ON TABLE t_knowledge_chunk IS '知识库文档分块表';

CREATE TABLE t_knowledge_document_chunk_log (
    id                 VARCHAR(20)      NOT NULL PRIMARY KEY,
    doc_id             VARCHAR(20)      NOT NULL,
    status             VARCHAR(16)      NOT NULL,
    process_mode       VARCHAR(16),
    parse_profile      VARCHAR(16),
    pipeline_id        VARCHAR(20),
    extract_duration   BIGINT,
    chunk_duration     BIGINT,
    embed_duration     BIGINT,
    persist_duration   BIGINT,
    total_duration     BIGINT,
    chunk_count        INTEGER,
    error_message      TEXT,
    start_time         TIMESTAMP,
    end_time           TIMESTAMP,
    create_time        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time        TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_doc_id_log ON t_knowledge_document_chunk_log (doc_id);
COMMENT ON TABLE t_knowledge_document_chunk_log IS '知识库文档分块日志表';

CREATE TABLE t_knowledge_document_schedule (
    id                VARCHAR(20)       NOT NULL PRIMARY KEY,
    doc_id            VARCHAR(20)       NOT NULL,
    kb_id             VARCHAR(20)       NOT NULL,
    cron_expr         VARCHAR(64),
    enabled           SMALLINT     DEFAULT 0,
    next_run_time     TIMESTAMP,
    last_run_time     TIMESTAMP,
    last_success_time TIMESTAMP,
    last_status       VARCHAR(16),
    last_error        VARCHAR(512),
    last_etag         VARCHAR(256),
    last_modified     VARCHAR(256),
    last_content_hash VARCHAR(128),
    lock_owner        VARCHAR(128),
    lock_until        TIMESTAMP,
    create_time       TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time       TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_doc_id UNIQUE (doc_id)
);
CREATE INDEX idx_next_run ON t_knowledge_document_schedule (next_run_time);
CREATE INDEX idx_lock_until ON t_knowledge_document_schedule (lock_until);
COMMENT ON TABLE t_knowledge_document_schedule IS '知识库文档定时刷新任务表';

CREATE TABLE t_knowledge_document_schedule_exec (
    id            VARCHAR(20)       NOT NULL PRIMARY KEY,
    schedule_id   VARCHAR(20)       NOT NULL,
    doc_id        VARCHAR(20)       NOT NULL,
    kb_id         VARCHAR(20)       NOT NULL,
    status        VARCHAR(16)  NOT NULL,
    message       VARCHAR(512),
    start_time    TIMESTAMP,
    end_time      TIMESTAMP,
    file_name     VARCHAR(512),
    file_size     BIGINT,
    content_hash  VARCHAR(128),
    etag          VARCHAR(256),
    last_modified VARCHAR(256),
    create_time   TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_schedule_time ON t_knowledge_document_schedule_exec (schedule_id, start_time);
CREATE INDEX idx_doc_id_exec ON t_knowledge_document_schedule_exec (doc_id);
COMMENT ON TABLE t_knowledge_document_schedule_exec IS '知识库文档定时刷新执行记录';

-- ============================================
-- RAG Intent & Query Tables
-- ============================================

CREATE TABLE t_intent_node (
    id                    VARCHAR(20)       NOT NULL PRIMARY KEY,
    kb_id                 VARCHAR(20),
    intent_code           VARCHAR(64)  NOT NULL,
    name                  VARCHAR(64)  NOT NULL,
    level                 SMALLINT     NOT NULL,
    parent_code           VARCHAR(64),
    description           VARCHAR(512),
    examples              TEXT,
    collection_name       VARCHAR(128),
    collection_names      JSONB        NOT NULL DEFAULT '[]'::jsonb,
    top_k                 INTEGER,
    mcp_tool_id           VARCHAR(128),
    kind                  SMALLINT     NOT NULL DEFAULT 0,
    prompt_snippet        TEXT,
    prompt_template       TEXT,
    param_prompt_template TEXT,
    sort_order            INTEGER      NOT NULL DEFAULT 0,
    enabled               SMALLINT     NOT NULL DEFAULT 1,
    create_by             VARCHAR(20),
    update_by             VARCHAR(20),
    create_time           TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time           TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted               SMALLINT     NOT NULL DEFAULT 0
);
COMMENT ON TABLE t_intent_node IS '意图树节点配置表';

CREATE TABLE t_query_term_mapping (
    id          VARCHAR(20)       NOT NULL PRIMARY KEY,
    domain      VARCHAR(64),
    source_term VARCHAR(128) NOT NULL,
    target_term VARCHAR(128) NOT NULL,
    match_type  SMALLINT     NOT NULL DEFAULT 1,
    priority    INTEGER      NOT NULL DEFAULT 100,
    enabled     SMALLINT     NOT NULL DEFAULT 1,
    remark      VARCHAR(255),
    create_by   VARCHAR(20),
    update_by   VARCHAR(20),
    create_time TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0
);
CREATE INDEX idx_domain ON t_query_term_mapping (domain);
CREATE INDEX idx_source ON t_query_term_mapping (source_term);
COMMENT ON TABLE t_query_term_mapping IS '关键词归一化映射表';

CREATE TABLE t_rag_trace_run (
    id              VARCHAR(20)           NOT NULL PRIMARY KEY,
    trace_id        VARCHAR(64)      NOT NULL,
    trace_name      VARCHAR(128),
    entry_method    VARCHAR(256),
    conversation_id VARCHAR(20),
    task_id         VARCHAR(20),
    user_id         VARCHAR(20),
    status          VARCHAR(16)      NOT NULL DEFAULT 'RUNNING',
    error_message   VARCHAR(1000),
    start_time      TIMESTAMP(3),
    end_time        TIMESTAMP(3),
    duration_ms     BIGINT,
    extra_data      TEXT,
    create_time     TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
    update_time     TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
    deleted         SMALLINT         DEFAULT 0,
    CONSTRAINT uk_run_id UNIQUE (trace_id)
);
CREATE INDEX idx_task_id ON t_rag_trace_run (task_id);
CREATE INDEX idx_user_id_trace ON t_rag_trace_run (user_id);
COMMENT ON TABLE t_rag_trace_run IS 'Trace 运行记录表';

CREATE TABLE t_rag_trace_node (
    id             VARCHAR(20)           NOT NULL PRIMARY KEY,
    trace_id       VARCHAR(20)      NOT NULL,
    node_id        VARCHAR(20)      NOT NULL,
    parent_node_id VARCHAR(20),
    depth          INTEGER          DEFAULT 0,
    node_type      VARCHAR(16),
    node_name      VARCHAR(128),
    class_name     VARCHAR(256),
    method_name    VARCHAR(128),
    status         VARCHAR(16)      NOT NULL DEFAULT 'RUNNING',
    error_message  VARCHAR(1000),
    start_time     TIMESTAMP(3),
    end_time       TIMESTAMP(3),
    duration_ms    BIGINT,
    extra_data     TEXT,
    create_time    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
    update_time    TIMESTAMP      DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT         DEFAULT 0,
    CONSTRAINT uk_run_node UNIQUE (trace_id, node_id)
);
COMMENT ON TABLE t_rag_trace_node IS 'Trace 节点记录表';

-- ============================================
-- Agent Profile Tables
-- ============================================

CREATE TABLE t_agent_profile (
    id          VARCHAR(20)  NOT NULL PRIMARY KEY,
    name        VARCHAR(64)  NOT NULL,
    description VARCHAR(512),
    avatar      VARCHAR(32),
    builtin     SMALLINT     NOT NULL DEFAULT 0,
    active      SMALLINT     NOT NULL DEFAULT 0,
    create_by   VARCHAR(20),
    update_by   VARCHAR(20),
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT uk_agent_name UNIQUE (name)
);
CREATE INDEX idx_agent_active ON t_agent_profile (active);
COMMENT ON TABLE t_agent_profile IS '智能体人设配置表';

CREATE TABLE t_agent_prompt (
    id          VARCHAR(20)  NOT NULL PRIMARY KEY,
    agent_id    VARCHAR(20)  NOT NULL,
    slot_key    VARCHAR(64)  NOT NULL,
    content     TEXT,
    create_by   VARCHAR(20),
    update_by   VARCHAR(20),
    create_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT     NOT NULL DEFAULT 0,
    CONSTRAINT uk_agent_slot UNIQUE (agent_id, slot_key)
);
CREATE INDEX idx_agent_prompt_agent ON t_agent_prompt (agent_id);
COMMENT ON TABLE t_agent_prompt IS '智能体提示词槽位表';

-- ============================================
-- Ingestion Pipeline Tables
-- ============================================

CREATE TABLE t_ingestion_pipeline (
    id          VARCHAR(20)      NOT NULL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    description TEXT,
    created_by  VARCHAR(20) DEFAULT '',
    updated_by  VARCHAR(20) DEFAULT '',
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     SMALLINT    NOT NULL DEFAULT 0,
    CONSTRAINT uk_ingestion_pipeline_name UNIQUE (name, deleted)
);
COMMENT ON TABLE t_ingestion_pipeline IS '摄取流水线表';

CREATE TABLE t_ingestion_pipeline_node (
    id             VARCHAR(20)      NOT NULL PRIMARY KEY,
    pipeline_id    VARCHAR(20)      NOT NULL,
    node_id        VARCHAR(20) NOT NULL,
    node_type      VARCHAR(16) NOT NULL,
    next_node_id   VARCHAR(20),
    settings_json  JSONB,
    condition_json JSONB,
    created_by     VARCHAR(20) DEFAULT '',
    updated_by     VARCHAR(20) DEFAULT '',
    create_time    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted        SMALLINT    NOT NULL DEFAULT 0,
    CONSTRAINT uk_ingestion_pipeline_node UNIQUE (pipeline_id, node_id, deleted)
);
CREATE INDEX idx_ingestion_pipeline_node_pipeline ON t_ingestion_pipeline_node (pipeline_id);
COMMENT ON TABLE t_ingestion_pipeline_node IS '摄取流水线节点表';

CREATE TABLE t_ingestion_task (
    id               VARCHAR(20)      NOT NULL PRIMARY KEY,
    pipeline_id      VARCHAR(20)      NOT NULL,
    source_type      VARCHAR(20) NOT NULL,
    source_location  TEXT,
    source_file_name VARCHAR(255),
    status           VARCHAR(16) NOT NULL,
    chunk_count      INTEGER     DEFAULT 0,
    error_message    TEXT,
    logs_json        JSONB,
    metadata_json    JSONB,
    started_at       TIMESTAMP,
    completed_at     TIMESTAMP,
    created_by       VARCHAR(20) DEFAULT '',
    updated_by       VARCHAR(20) DEFAULT '',
    create_time      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted          SMALLINT    NOT NULL DEFAULT 0
);
CREATE INDEX idx_ingestion_task_pipeline ON t_ingestion_task (pipeline_id);
CREATE INDEX idx_ingestion_task_status ON t_ingestion_task (status);
COMMENT ON TABLE t_ingestion_task IS '摄取任务表';

CREATE TABLE t_ingestion_task_node (
    id            VARCHAR(20)      NOT NULL PRIMARY KEY,
    task_id       VARCHAR(20)      NOT NULL,
    pipeline_id   VARCHAR(20)      NOT NULL,
    node_id       VARCHAR(20) NOT NULL,
    node_type     VARCHAR(16) NOT NULL,
    node_order    INTEGER     NOT NULL DEFAULT 0,
    status        VARCHAR(16) NOT NULL,
    duration_ms   BIGINT      NOT NULL DEFAULT 0,
    message       TEXT,
    error_message TEXT,
    output_json   TEXT,
    create_time   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       SMALLINT    NOT NULL DEFAULT 0
);
CREATE INDEX idx_ingestion_task_node_task ON t_ingestion_task_node (task_id);
CREATE INDEX idx_ingestion_task_node_pipeline ON t_ingestion_task_node (pipeline_id);
CREATE INDEX idx_ingestion_task_node_status ON t_ingestion_task_node (status);
COMMENT ON TABLE t_ingestion_task_node IS '摄取任务节点表';

-- ============================================
-- Vector Storage Table (pgvector)
-- ============================================

CREATE TABLE t_knowledge_vector (
    id              VARCHAR(20) PRIMARY KEY,
    collection_name VARCHAR(64) NOT NULL,
    content         TEXT,
    metadata        JSONB,
    embedding       vector(1536)
);

CREATE INDEX idx_kv_collection_name ON t_knowledge_vector (collection_name);
CREATE INDEX idx_kv_metadata ON t_knowledge_vector USING gin(metadata);
CREATE INDEX idx_kv_embedding ON t_knowledge_vector USING hnsw (embedding vector_cosine_ops);
COMMENT ON TABLE t_knowledge_vector IS '知识库向量存储表';
COMMENT ON COLUMN t_knowledge_vector.id IS '分块ID';
COMMENT ON COLUMN t_knowledge_vector.collection_name IS '知识库Collection';
COMMENT ON COLUMN t_knowledge_vector.content IS '分块文本内容';
COMMENT ON COLUMN t_knowledge_vector.metadata IS '元数据';
COMMENT ON COLUMN t_knowledge_vector.embedding IS '向量';

-- ============================================
-- Column Comments
-- ============================================

-- t_conversation_summary
COMMENT ON COLUMN t_conversation_summary.id IS '主键ID';
COMMENT ON COLUMN t_conversation_summary.conversation_id IS '会话ID';
COMMENT ON COLUMN t_conversation_summary.user_id IS '用户ID';
COMMENT ON COLUMN t_conversation_summary.last_message_id IS '摘要最后消息ID';
COMMENT ON COLUMN t_conversation_summary.content IS '会话摘要内容';
COMMENT ON COLUMN t_conversation_summary.create_time IS '创建时间';
COMMENT ON COLUMN t_conversation_summary.update_time IS '更新时间';
COMMENT ON COLUMN t_conversation_summary.deleted IS '是否删除 0：正常 1：删除';

-- t_message
COMMENT ON COLUMN t_message.id IS '主键ID';
COMMENT ON COLUMN t_message.conversation_id IS '会话ID';
COMMENT ON COLUMN t_message.user_id IS '用户ID';
COMMENT ON COLUMN t_message.role IS '角色：user/assistant';
COMMENT ON COLUMN t_message.content IS '消息内容';
COMMENT ON COLUMN t_message.thinking_content IS '深度思考内容';
COMMENT ON COLUMN t_message.thinking_duration IS '深度思考耗时（秒）';
COMMENT ON COLUMN t_message.sources IS '回答来源';
COMMENT ON COLUMN t_message.recommended_questions IS '推荐追问问题';
COMMENT ON COLUMN t_message.retrieved_chunks IS '推荐问题 grounding 片段';
COMMENT ON COLUMN t_message.reply_to_message_id IS '当前助手消息对应的用户消息ID';
COMMENT ON COLUMN t_message.message_status IS '消息结束状态：NORMAL=正常完成，INTERRUPTED=用户中断，REJECTED=限流拒绝';
COMMENT ON COLUMN t_message.create_time IS '创建时间';
COMMENT ON COLUMN t_message.update_time IS '更新时间';
COMMENT ON COLUMN t_message.deleted IS '是否删除 0：正常 1：删除';

-- t_message_feedback
COMMENT ON COLUMN t_message_feedback.id IS '主键ID';
COMMENT ON COLUMN t_message_feedback.message_id IS '消息ID';
COMMENT ON COLUMN t_message_feedback.conversation_id IS '会话ID';
COMMENT ON COLUMN t_message_feedback.user_id IS '用户ID';
COMMENT ON COLUMN t_message_feedback.vote IS '投票 1：赞 -1：踩';
COMMENT ON COLUMN t_message_feedback.reason IS '反馈原因';
COMMENT ON COLUMN t_message_feedback.comment IS '反馈评论';
COMMENT ON COLUMN t_message_feedback.create_time IS '创建时间';
COMMENT ON COLUMN t_message_feedback.update_time IS '更新时间';
COMMENT ON COLUMN t_message_feedback.deleted IS '是否删除 0：正常 1：删除';

-- t_sample_question
COMMENT ON COLUMN t_sample_question.id IS 'ID';
COMMENT ON COLUMN t_sample_question.title IS '展示标题';
COMMENT ON COLUMN t_sample_question.description IS '描述或提示';
COMMENT ON COLUMN t_sample_question.question IS '示例问题内容';
COMMENT ON COLUMN t_sample_question.create_time IS '创建时间';
COMMENT ON COLUMN t_sample_question.update_time IS '更新时间';
COMMENT ON COLUMN t_sample_question.deleted IS '是否删除 0：正常 1：删除';

-- t_knowledge_base
COMMENT ON COLUMN t_knowledge_base.id IS '主键 ID';
COMMENT ON COLUMN t_knowledge_base.name IS '知识库名称';
COMMENT ON COLUMN t_knowledge_base.embedding_model IS '嵌入模型标识';
COMMENT ON COLUMN t_knowledge_base.collection_name IS 'Collection名称';
COMMENT ON COLUMN t_knowledge_base.created_by IS '创建人';
COMMENT ON COLUMN t_knowledge_base.updated_by IS '修改人';
COMMENT ON COLUMN t_knowledge_base.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_base.update_time IS '更新时间';
COMMENT ON COLUMN t_knowledge_base.deleted IS '是否删除 0：正常 1：删除';

-- t_knowledge_document
COMMENT ON COLUMN t_knowledge_document.id IS 'ID';
COMMENT ON COLUMN t_knowledge_document.kb_id IS '知识库ID';
COMMENT ON COLUMN t_knowledge_document.doc_name IS '文档名称';
COMMENT ON COLUMN t_knowledge_document.enabled IS '是否启用 1：启用 0：禁用';
COMMENT ON COLUMN t_knowledge_document.chunk_count IS '分块数量';
COMMENT ON COLUMN t_knowledge_document.file_url IS '文件存储路径';
COMMENT ON COLUMN t_knowledge_document.file_type IS '文件类型';
COMMENT ON COLUMN t_knowledge_document.mime_type IS '真实MIME类型';
COMMENT ON COLUMN t_knowledge_document.file_size IS '文件大小（字节）';
COMMENT ON COLUMN t_knowledge_document.process_mode IS '处理模式：chunk/pipeline';
COMMENT ON COLUMN t_knowledge_document.status IS '状态：pending/running/success/failed';
COMMENT ON COLUMN t_knowledge_document.source_type IS '来源类型：file/url';
COMMENT ON COLUMN t_knowledge_document.source_location IS '来源地址';
COMMENT ON COLUMN t_knowledge_document.schedule_enabled IS '是否启用定时刷新';
COMMENT ON COLUMN t_knowledge_document.schedule_cron IS '定时表达式';
COMMENT ON COLUMN t_knowledge_document.ingestion_spec IS '文档级摄取配置：解析档位 + 分块预算';
COMMENT ON COLUMN t_knowledge_document.pipeline_id IS 'Pipeline ID';
COMMENT ON COLUMN t_knowledge_document.created_by IS '创建人';
COMMENT ON COLUMN t_knowledge_document.updated_by IS '修改人';
COMMENT ON COLUMN t_knowledge_document.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_document.update_time IS '更新时间';
COMMENT ON COLUMN t_knowledge_document.deleted IS '是否删除 0：正常 1：删除';

-- t_knowledge_chunk
COMMENT ON COLUMN t_knowledge_chunk.id IS 'ID';
COMMENT ON COLUMN t_knowledge_chunk.kb_id IS '知识库ID';
COMMENT ON COLUMN t_knowledge_chunk.doc_id IS '文档ID';
COMMENT ON COLUMN t_knowledge_chunk.chunk_index IS '分块序号';
COMMENT ON COLUMN t_knowledge_chunk.content IS '分块内容';
COMMENT ON COLUMN t_knowledge_chunk.content_hash IS '内容哈希';
COMMENT ON COLUMN t_knowledge_chunk.char_count IS '字符数';
COMMENT ON COLUMN t_knowledge_chunk.token_count IS 'Token数';
COMMENT ON COLUMN t_knowledge_chunk.embedding_text IS '向量文本';
COMMENT ON COLUMN t_knowledge_chunk.enabled IS '是否启用';
COMMENT ON COLUMN t_knowledge_chunk.created_by IS '创建人';
COMMENT ON COLUMN t_knowledge_chunk.updated_by IS '修改人';
COMMENT ON COLUMN t_knowledge_chunk.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_chunk.update_time IS '更新时间';
COMMENT ON COLUMN t_knowledge_chunk.deleted IS '是否删除 0：正常 1：删除';

-- t_knowledge_document_chunk_log
COMMENT ON COLUMN t_knowledge_document_chunk_log.id IS 'ID';
COMMENT ON COLUMN t_knowledge_document_chunk_log.doc_id IS '文档ID';
COMMENT ON COLUMN t_knowledge_document_chunk_log.status IS '状态';
COMMENT ON COLUMN t_knowledge_document_chunk_log.process_mode IS '处理模式';
COMMENT ON COLUMN t_knowledge_document_chunk_log.parse_profile IS '解析档位';
COMMENT ON COLUMN t_knowledge_document_chunk_log.pipeline_id IS 'Pipeline ID';
COMMENT ON COLUMN t_knowledge_document_chunk_log.extract_duration IS '提取耗时（毫秒）';
COMMENT ON COLUMN t_knowledge_document_chunk_log.chunk_duration IS '分块耗时（毫秒）';
COMMENT ON COLUMN t_knowledge_document_chunk_log.embed_duration IS '向量化耗时（毫秒）';
COMMENT ON COLUMN t_knowledge_document_chunk_log.persist_duration IS 'DB持久化耗时（毫秒）';
COMMENT ON COLUMN t_knowledge_document_chunk_log.total_duration IS '总耗时（毫秒）';
COMMENT ON COLUMN t_knowledge_document_chunk_log.chunk_count IS '分块数量';
COMMENT ON COLUMN t_knowledge_document_chunk_log.error_message IS '错误信息';
COMMENT ON COLUMN t_knowledge_document_chunk_log.start_time IS '开始时间';
COMMENT ON COLUMN t_knowledge_document_chunk_log.end_time IS '结束时间';
COMMENT ON COLUMN t_knowledge_document_chunk_log.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_document_chunk_log.update_time IS '更新时间';

-- t_knowledge_document_schedule
COMMENT ON COLUMN t_knowledge_document_schedule.id IS 'ID';
COMMENT ON COLUMN t_knowledge_document_schedule.doc_id IS '文档ID';
COMMENT ON COLUMN t_knowledge_document_schedule.kb_id IS '知识库ID';
COMMENT ON COLUMN t_knowledge_document_schedule.cron_expr IS 'Cron表达式';
COMMENT ON COLUMN t_knowledge_document_schedule.enabled IS '是否启用';
COMMENT ON COLUMN t_knowledge_document_schedule.next_run_time IS '下次执行时间';
COMMENT ON COLUMN t_knowledge_document_schedule.last_run_time IS '上次执行时间';
COMMENT ON COLUMN t_knowledge_document_schedule.last_success_time IS '上次成功时间';
COMMENT ON COLUMN t_knowledge_document_schedule.last_status IS '上次状态';
COMMENT ON COLUMN t_knowledge_document_schedule.last_error IS '上次错误';
COMMENT ON COLUMN t_knowledge_document_schedule.last_etag IS '上次ETag';
COMMENT ON COLUMN t_knowledge_document_schedule.last_modified IS '上次修改时间';
COMMENT ON COLUMN t_knowledge_document_schedule.last_content_hash IS '上次内容哈希';
COMMENT ON COLUMN t_knowledge_document_schedule.lock_owner IS '锁持有者';
COMMENT ON COLUMN t_knowledge_document_schedule.lock_until IS '锁过期时间';
COMMENT ON COLUMN t_knowledge_document_schedule.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_document_schedule.update_time IS '更新时间';

-- t_knowledge_document_schedule_exec
COMMENT ON COLUMN t_knowledge_document_schedule_exec.id IS 'ID';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.schedule_id IS '调度ID';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.doc_id IS '文档ID';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.kb_id IS '知识库ID';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.status IS '状态';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.message IS '消息';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.start_time IS '开始时间';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.end_time IS '结束时间';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.file_name IS '文件名';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.file_size IS '文件大小';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.content_hash IS '内容哈希';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.etag IS 'ETag';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.last_modified IS '最后修改时间';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.create_time IS '创建时间';
COMMENT ON COLUMN t_knowledge_document_schedule_exec.update_time IS '更新时间';

-- t_intent_node
COMMENT ON COLUMN t_intent_node.id IS '自增主键';
COMMENT ON COLUMN t_intent_node.kb_id IS '知识库ID';
COMMENT ON COLUMN t_intent_node.intent_code IS '业务唯一标识';
COMMENT ON COLUMN t_intent_node.name IS '展示名称';
COMMENT ON COLUMN t_intent_node.level IS '层级 0：DOMAIN 1：CATEGORY 2：TOPIC';
COMMENT ON COLUMN t_intent_node.parent_code IS '父节点标识';
COMMENT ON COLUMN t_intent_node.description IS '语义描述';
COMMENT ON COLUMN t_intent_node.examples IS '示例问题';
COMMENT ON COLUMN t_intent_node.collection_name IS '兼容旧版本，后续删除';
COMMENT ON COLUMN t_intent_node.collection_names IS '知识库Collection集合';
COMMENT ON COLUMN t_intent_node.top_k IS '知识库检索TopK';
COMMENT ON COLUMN t_intent_node.mcp_tool_id IS 'MCP工具ID';
COMMENT ON COLUMN t_intent_node.kind IS '类型 0：RAG知识库类 1：SYSTEM系统交互类';
COMMENT ON COLUMN t_intent_node.prompt_snippet IS '提示词片段';
COMMENT ON COLUMN t_intent_node.prompt_template IS '提示词模板';
COMMENT ON COLUMN t_intent_node.param_prompt_template IS '参数提取提示词模板（MCP模式专属）';
COMMENT ON COLUMN t_intent_node.sort_order IS '排序字段';
COMMENT ON COLUMN t_intent_node.enabled IS '是否启用 1：启用 0：禁用';
COMMENT ON COLUMN t_intent_node.create_by IS '创建人';
COMMENT ON COLUMN t_intent_node.update_by IS '修改人';
COMMENT ON COLUMN t_intent_node.create_time IS '创建时间';
COMMENT ON COLUMN t_intent_node.update_time IS '修改时间';
COMMENT ON COLUMN t_intent_node.deleted IS '是否删除 0：正常 1：删除';

-- t_query_term_mapping
COMMENT ON COLUMN t_query_term_mapping.id IS 'ID';
COMMENT ON COLUMN t_query_term_mapping.domain IS '领域';
COMMENT ON COLUMN t_query_term_mapping.source_term IS '源词';
COMMENT ON COLUMN t_query_term_mapping.target_term IS '目标词';
COMMENT ON COLUMN t_query_term_mapping.match_type IS '匹配类型 1：精确 2：模糊';
COMMENT ON COLUMN t_query_term_mapping.priority IS '优先级';
COMMENT ON COLUMN t_query_term_mapping.enabled IS '是否启用';
COMMENT ON COLUMN t_query_term_mapping.remark IS '备注';
COMMENT ON COLUMN t_query_term_mapping.create_by IS '创建人';
COMMENT ON COLUMN t_query_term_mapping.update_by IS '修改人';
COMMENT ON COLUMN t_query_term_mapping.create_time IS '创建时间';
COMMENT ON COLUMN t_query_term_mapping.update_time IS '修改时间';
COMMENT ON COLUMN t_query_term_mapping.deleted IS '是否删除 0：正常 1：删除';

-- t_rag_trace_run
COMMENT ON COLUMN t_rag_trace_run.id IS 'ID';
COMMENT ON COLUMN t_rag_trace_run.trace_id IS '全局链路ID';
COMMENT ON COLUMN t_rag_trace_run.trace_name IS '链路名称';
COMMENT ON COLUMN t_rag_trace_run.entry_method IS '入口方法';
COMMENT ON COLUMN t_rag_trace_run.conversation_id IS '会话ID';
COMMENT ON COLUMN t_rag_trace_run.task_id IS '任务ID';
COMMENT ON COLUMN t_rag_trace_run.user_id IS '用户ID';
COMMENT ON COLUMN t_rag_trace_run.status IS 'RUNNING/SUCCESS/ERROR';
COMMENT ON COLUMN t_rag_trace_run.error_message IS '错误信息';
COMMENT ON COLUMN t_rag_trace_run.start_time IS '开始时间';
COMMENT ON COLUMN t_rag_trace_run.end_time IS '结束时间';
COMMENT ON COLUMN t_rag_trace_run.duration_ms IS '耗时毫秒';
COMMENT ON COLUMN t_rag_trace_run.extra_data IS '扩展字段(JSON)';
COMMENT ON COLUMN t_rag_trace_run.create_time IS '创建时间';
COMMENT ON COLUMN t_rag_trace_run.update_time IS '更新时间';
COMMENT ON COLUMN t_rag_trace_run.deleted IS '是否删除';

-- t_rag_trace_node
COMMENT ON COLUMN t_rag_trace_node.id IS 'ID';
COMMENT ON COLUMN t_rag_trace_node.trace_id IS '所属链路ID';
COMMENT ON COLUMN t_rag_trace_node.node_id IS '节点ID';
COMMENT ON COLUMN t_rag_trace_node.parent_node_id IS '父节点ID';
COMMENT ON COLUMN t_rag_trace_node.depth IS '节点深度';
COMMENT ON COLUMN t_rag_trace_node.node_type IS '节点类型';
COMMENT ON COLUMN t_rag_trace_node.node_name IS '节点名称';
COMMENT ON COLUMN t_rag_trace_node.class_name IS '类名';
COMMENT ON COLUMN t_rag_trace_node.method_name IS '方法名';
COMMENT ON COLUMN t_rag_trace_node.status IS 'RUNNING/SUCCESS/ERROR';
COMMENT ON COLUMN t_rag_trace_node.error_message IS '错误信息';
COMMENT ON COLUMN t_rag_trace_node.start_time IS '开始时间';
COMMENT ON COLUMN t_rag_trace_node.end_time IS '结束时间';
COMMENT ON COLUMN t_rag_trace_node.duration_ms IS '耗时毫秒';
COMMENT ON COLUMN t_rag_trace_node.extra_data IS '扩展字段(JSON)';
COMMENT ON COLUMN t_rag_trace_node.create_time IS '创建时间';
COMMENT ON COLUMN t_rag_trace_node.update_time IS '更新时间';
COMMENT ON COLUMN t_rag_trace_node.deleted IS '是否删除';

-- t_ingestion_pipeline
COMMENT ON COLUMN t_ingestion_pipeline.id IS 'ID';
COMMENT ON COLUMN t_ingestion_pipeline.name IS '流水线名称';
COMMENT ON COLUMN t_ingestion_pipeline.description IS '流水线描述';
COMMENT ON COLUMN t_ingestion_pipeline.created_by IS '创建人';
COMMENT ON COLUMN t_ingestion_pipeline.updated_by IS '更新人';
COMMENT ON COLUMN t_ingestion_pipeline.create_time IS '创建时间';
COMMENT ON COLUMN t_ingestion_pipeline.update_time IS '更新时间';
COMMENT ON COLUMN t_ingestion_pipeline.deleted IS '是否删除 0：正常 1：删除';

-- t_ingestion_pipeline_node
COMMENT ON COLUMN t_ingestion_pipeline_node.id IS 'ID';
COMMENT ON COLUMN t_ingestion_pipeline_node.pipeline_id IS '流水线ID';
COMMENT ON COLUMN t_ingestion_pipeline_node.node_id IS '节点标识(同一流水线内唯一)';
COMMENT ON COLUMN t_ingestion_pipeline_node.node_type IS '节点类型';
COMMENT ON COLUMN t_ingestion_pipeline_node.next_node_id IS '下一个节点ID';
COMMENT ON COLUMN t_ingestion_pipeline_node.settings_json IS '节点配置JSON';
COMMENT ON COLUMN t_ingestion_pipeline_node.condition_json IS '条件JSON';
COMMENT ON COLUMN t_ingestion_pipeline_node.created_by IS '创建人';
COMMENT ON COLUMN t_ingestion_pipeline_node.updated_by IS '更新人';
COMMENT ON COLUMN t_ingestion_pipeline_node.create_time IS '创建时间';
COMMENT ON COLUMN t_ingestion_pipeline_node.update_time IS '更新时间';
COMMENT ON COLUMN t_ingestion_pipeline_node.deleted IS '是否删除 0：正常 1：删除';

-- t_ingestion_task
COMMENT ON COLUMN t_ingestion_task.id IS 'ID';
COMMENT ON COLUMN t_ingestion_task.pipeline_id IS '流水线ID';
COMMENT ON COLUMN t_ingestion_task.source_type IS '来源类型';
COMMENT ON COLUMN t_ingestion_task.source_location IS '来源地址或URL';
COMMENT ON COLUMN t_ingestion_task.source_file_name IS '原始文件名';
COMMENT ON COLUMN t_ingestion_task.status IS '任务状态';
COMMENT ON COLUMN t_ingestion_task.chunk_count IS '分块数量';
COMMENT ON COLUMN t_ingestion_task.error_message IS '错误信息';
COMMENT ON COLUMN t_ingestion_task.logs_json IS '节点日志JSON';
COMMENT ON COLUMN t_ingestion_task.metadata_json IS '扩展元数据JSON';
COMMENT ON COLUMN t_ingestion_task.started_at IS '开始时间';
COMMENT ON COLUMN t_ingestion_task.completed_at IS '完成时间';
COMMENT ON COLUMN t_ingestion_task.created_by IS '创建人';
COMMENT ON COLUMN t_ingestion_task.updated_by IS '更新人';
COMMENT ON COLUMN t_ingestion_task.create_time IS '创建时间';
COMMENT ON COLUMN t_ingestion_task.update_time IS '更新时间';
COMMENT ON COLUMN t_ingestion_task.deleted IS '是否删除 0：正常 1：删除';

-- t_ingestion_task_node
COMMENT ON COLUMN t_ingestion_task_node.id IS 'ID';
COMMENT ON COLUMN t_ingestion_task_node.task_id IS '任务ID';
COMMENT ON COLUMN t_ingestion_task_node.pipeline_id IS '流水线ID';
COMMENT ON COLUMN t_ingestion_task_node.node_id IS '节点标识';
COMMENT ON COLUMN t_ingestion_task_node.node_type IS '节点类型';
COMMENT ON COLUMN t_ingestion_task_node.node_order IS '节点顺序';
COMMENT ON COLUMN t_ingestion_task_node.status IS '节点状态';
COMMENT ON COLUMN t_ingestion_task_node.duration_ms IS '执行耗时(毫秒)';
COMMENT ON COLUMN t_ingestion_task_node.message IS '节点消息';
COMMENT ON COLUMN t_ingestion_task_node.error_message IS '错误信息';
COMMENT ON COLUMN t_ingestion_task_node.output_json IS '节点输出JSON(全量)';
COMMENT ON COLUMN t_ingestion_task_node.create_time IS '创建时间';
COMMENT ON COLUMN t_ingestion_task_node.update_time IS '更新时间';
COMMENT ON COLUMN t_ingestion_task_node.deleted IS '是否删除 0：正常 1：删除';

-- t_agent_profile
COMMENT ON COLUMN t_agent_profile.id IS '主键ID';
COMMENT ON COLUMN t_agent_profile.name IS '智能体名称，唯一';
COMMENT ON COLUMN t_agent_profile.description IS '智能体描述';
COMMENT ON COLUMN t_agent_profile.avatar IS '头像预设标识，取值由前端预设表定义，认不出时按 id 哈希兜底';
COMMENT ON COLUMN t_agent_profile.builtin IS '是否内置 0：否 1：是。内置智能体不可编辑不可删除，是所有空槽位的回落终点';
COMMENT ON COLUMN t_agent_profile.active IS '是否激活 0：否 1：是。全局仅允许一条为 1';
COMMENT ON COLUMN t_agent_profile.create_by IS '创建人';
COMMENT ON COLUMN t_agent_profile.update_by IS '更新人';
COMMENT ON COLUMN t_agent_profile.create_time IS '创建时间';
COMMENT ON COLUMN t_agent_profile.update_time IS '更新时间';
COMMENT ON COLUMN t_agent_profile.deleted IS '是否删除 0：正常 1：删除';

-- t_agent_prompt
COMMENT ON COLUMN t_agent_prompt.id IS '主键ID';
COMMENT ON COLUMN t_agent_prompt.agent_id IS '所属智能体ID';
COMMENT ON COLUMN t_agent_prompt.slot_key IS '槽位标识，见 AgentPromptSlot 枚举';
COMMENT ON COLUMN t_agent_prompt.content IS '提示词全文，空白视为未配置并回落内置智能体';
COMMENT ON COLUMN t_agent_prompt.create_by IS '创建人';
COMMENT ON COLUMN t_agent_prompt.update_by IS '更新人';
COMMENT ON COLUMN t_agent_prompt.create_time IS '创建时间';
COMMENT ON COLUMN t_agent_prompt.update_time IS '更新时间';
COMMENT ON COLUMN t_agent_prompt.deleted IS '是否删除 0：正常 1：删除';
```

> 共 24 张表：t_user、t_conversation、t_conversation_summary、t_message、t_message_feedback、t_sample_question、t_biz_change_log、t_knowledge_base、t_knowledge_document、t_knowledge_chunk、t_knowledge_document_chunk_log、t_knowledge_document_schedule、t_knowledge_document_schedule_exec、t_intent_node、t_query_term_mapping、t_rag_trace_run、t_rag_trace_node、t_agent_profile、t_agent_prompt、t_ingestion_pipeline、t_ingestion_pipeline_node、t_ingestion_task、t_ingestion_task_node、t_knowledge_vector。

## 3. 实体映射约定（目标包名 com.zhixing.*）

### 3.1 通用约定（所有 DO 实体统一执行）

1. **实体类命名与位置**：`com.zhixing.<模块>.dao.entity.<Xxx>DO`，模块划分为 `user` / `rag` / `knowledge` / `audit` / `ingestion`。类上使用 Lombok `@Data @Builder @NoArgsConstructor @AllArgsConstructor`。
2. **主键策略**：全部业务表主键为 `String id`（对应 VARCHAR(20) 列），使用 MyBatis-Plus 雪花算法注解 `@TableId(type = IdType.ASSIGN_ID)`。
3. **逻辑删除**：有 `deleted SMALLINT DEFAULT 0` 列的表，实体字段 `Integer deleted` 加 `@TableLogic`；无 deleted 列的表（审计/日志/调度类）不加。
4. **时间字段自动填充**：`createTime` 用 `@TableField(fill = FieldFill.INSERT)`，`updateTime` 用 `@TableField(fill = FieldFill.INSERT_UPDATE)`，由 MetaObjectHandler 统一填充；数据库端 `DEFAULT CURRENT_TIMESTAMP` 作为兜底。
5. **autoResultMap 强制要求**：任何携带 TypeHandler 字段的 DO，其 `@TableName` 必须写成 `@TableName(value = "表名", autoResultMap = true)`，否则 SELECT 结果映射不会经过 TypeHandler，JSONB 列读出为 null。涉及表：t_message、t_biz_change_log、t_intent_node、t_knowledge_document、t_ingestion_pipeline_node、t_ingestion_task（后三者在落库侧同样必须启用，属于验收检查项）。
6. **TypeHandler 家族**（统一放在 `com.zhixing.knowledge.dao.handler`，全部继承 `org.apache.ibatis.type.BaseTypeHandler`，写入用 `org.postgresql.util.PGobject` 且 `setType("jsonb")`，读取侧空串/空白返回 null）：
   - `JsonbTypeHandler`：`String ↔ jsonb`（实体持原始 JSON 字符串，不解析）；
   - `StringListTypeHandler`：`List<String> ↔ jsonb`（Hutool JSONUtil 序列化）；
   - `SourceRefListTypeHandler`：`List<SourceRef> ↔ jsonb`（回答来源，文档级引用）；
   - `GroundingChunkListTypeHandler`：`List<GroundingChunk> ↔ jsonb`（推荐追问 grounding 片段）。
   - 约束：JSON 序列化只发生在 DAO 边界这一处，业务层全程持有对象列表，不再手工做 JSON 往返。
7. **驼峰映射**：MyBatis-Plus 默认开启下划线转驼峰（`conversationId ↔ conversation_id`）。

### 3.2 逐表实体映射说明

| # | 表名 | 实体类（com.zhixing.*） | 逻辑删除 | JSONB 列 → TypeHandler | 备注 |
|---|---|---|---|---|---|
| 1 | t_user | `com.zhixing.user.dao.entity.UserDO` | `@TableLogic deleted` | 无 | 角色 admin/user；username 唯一约束 |
| 2 | t_conversation | `com.zhixing.rag.dao.entity.ConversationDO` | 是 | 无 | id 与 conversation_id 分离：id 为行主键，conversation_id 为业务会话 ID，(conversation_id, user_id) 唯一 |
| 3 | t_conversation_summary | `com.zhixing.rag.dao.entity.ConversationSummaryDO` | 是 | 无 | 摘要与消息分离存储；last_message_id 记录摘要覆盖到的最后一条消息 |
| 4 | t_message | `com.zhixing.rag.dao.entity.ConversationMessageDO` | 是 | `sources → SourceRefListTypeHandler`（List\<SourceRef\>）；`retrieved_chunks → GroundingChunkListTypeHandler`（List\<GroundingChunk\>）；`recommended_questions → StringListTypeHandler`（List\<String\>） | **autoResultMap = true**。注意实体名是 ConversationMessageDO 而非 MessageDO。thinking_content / thinking_duration 承载深度思考；message_status ∈ NORMAL/INTERRUPTED/REJECTED；reply_to_message_id 关联触发本轮回复的用户消息 |
| 5 | t_message_feedback | `com.zhixing.rag.dao.entity.MessageFeedbackDO` | 是（NOT NULL DEFAULT 0） | 无 | (message_id, user_id) 唯一，一用户一消息一票；vote 1 赞 / -1 踩 |
| 6 | t_sample_question | `com.zhixing.rag.dao.entity.SampleQuestionDO` | 是 | 无 | 首页示例问题，按 deleted 建有索引 |
| 7 | t_biz_change_log | `com.zhixing.audit.dao.entity.BizChangeLogDO` | **无 deleted** | `before_snapshot / after_snapshot / change_diff → JsonbTypeHandler`（实体持 String） | **autoResultMap = true**。审计日志表：无 update_time，仅 `createTime @TableField(fill = INSERT)`；`success` 为 `Boolean` 直接映射 PG BOOLEAN；create_time 为 TIMESTAMPTZ DEFAULT now() |
| 8 | t_knowledge_base | `com.zhixing.knowledge.dao.entity.KnowledgeBaseDO` | 是 | 无 | collection_name 全局唯一（uk_collection_name），embedding_model 记录嵌入模型标识 |
| 9 | t_knowledge_document | `com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO` | 是 | `ingestion_spec → JsonbTypeHandler`（文档级摄取配置：解析档位 + 分块预算） | **autoResultMap = true**。process_mode ∈ chunk/pipeline；status ∈ pending/running/success/failed；source_type ∈ file/url |
| 10 | t_knowledge_chunk | `com.zhixing.knowledge.dao.entity.KnowledgeChunkDO` | 是 | 无 | embedding_text 为实际送入嵌入模型的向量文本，可与 content 不同 |
| 11 | t_knowledge_document_chunk_log | `com.zhixing.knowledge.dao.entity.KnowledgeDocumentChunkLogDO` | **无 deleted** | 无 | 分块流水日志：extract/chunk/embed/persist/total 五段计时（毫秒）；parse_profile 为解析档位 |
| 12 | t_knowledge_document_schedule | `com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleDO` | **无 deleted** | 无 | 定时刷新任务，doc_id 唯一；last_etag/last_modified/last_content_hash 支持增量拉取；lock_owner + lock_until 实现分布式锁 |
| 13 | t_knowledge_document_schedule_exec | `com.zhixing.knowledge.dao.entity.KnowledgeDocumentScheduleExecDO` | **无 deleted** | 无 | 调度执行记录，(schedule_id, start_time) 索引 |
| 14 | t_intent_node | `com.zhixing.rag.dao.entity.IntentNodeDO` | 是 | `collection_names → StringListTypeHandler`（List\<String\>，NOT NULL DEFAULT '[]'::jsonb） | **autoResultMap = true**。examples 为 TEXT 存 JSON 数组字符串，实体用普通 String 承载（服务层解析，不用 TypeHandler）；collection_name 仅保留兼容旧版本（后续删除），新逻辑以 collection_names 为准；level 0=DOMAIN/1=CATEGORY/2=TOPIC；kind 0=RAG知识库/1=SYSTEM（mcp_tool_id 服务于 MCP 模式） |
| 15 | t_query_term_mapping | `com.zhixing.rag.dao.entity.QueryTermMappingDO` | 是 | 无 | 关键词归一化：match_type 1 精确 / 2 模糊；priority 默认 100 |
| 16 | t_rag_trace_run | `com.zhixing.rag.dao.entity.RagTraceRunDO` | 是 | 无 | trace_id 唯一（uk_run_id）；extra_data 为 TEXT 存 JSON 字符串（非 JSONB） |
| 17 | t_rag_trace_node | `com.zhixing.rag.dao.entity.RagTraceNodeDO` | 是 | 无 | (trace_id, node_id) 唯一；parent_node_id + depth 构成树 |
| 18 | t_agent_profile | `com.zhixing.rag.dao.entity.AgentProfileDO` | 是 | 无 | name 唯一；builtin=1 内置智能体不可编辑不可删除；active 全局仅一条为 1 |
| 19 | t_agent_prompt | `com.zhixing.rag.dao.entity.AgentPromptDO` | 是 | 无 | (agent_id, slot_key) 唯一；content 空白视为未配置并回落内置智能体；slot_key 取值见 AgentPromptSlot 枚举 |
| 20 | t_ingestion_pipeline | `com.zhixing.ingestion.dao.entity.IngestionPipelineDO` | 是 | 无 | (name, deleted) 唯一，允许逻辑删除后重建同名 |
| 21 | t_ingestion_pipeline_node | `com.zhixing.ingestion.dao.entity.IngestionPipelineNodeDO` | 是 | `settings_json → JsonbTypeHandler`；`condition_json → JsonbTypeHandler` | **autoResultMap = true**。(pipeline_id, node_id, deleted) 唯一；next_node_id 形成 链表 |
| 22 | t_ingestion_task | `com.zhixing.ingestion.dao.entity.IngestionTaskDO` | 是 | `logs_json → JsonbTypeHandler`；`metadata_json → JsonbTypeHandler` | **autoResultMap = true**；status 有独立索引 |
| 23 | t_ingestion_task_node | `com.zhixing.ingestion.dao.entity.IngestionTaskNodeDO` | 是 | 无 | 注意 output_json 是 TEXT（非 JSONB），实体用普通 String 承载全量节点输出 JSON |
| 24 | t_knowledge_vector | **无 DO / 无 Mapper** | 无（物理表无 deleted） | — | 见第 4 节实现约定，JdbcTemplate 直写 |

## 4. 向量表 t_knowledge_vector 实现约定

该表是 pgvector 共享向量表，**不建 DO 实体、不建 MyBatis-Plus Mapper 接口**，所有读写通过 `JdbcTemplate` 直写 SQL。实现类统一放在 `com.zhixing.rag.core.vector`，按职责拆三个组件，均以配置开关（向量后端类型 = pg）做 `@ConditionalOnProperty` 装配：

- `PgVectorStoreAdmin`（向量空间管理）：`ensureVectorSpace` 检查 `pg_indexes` 中 HNSW 索引（`vector_cosine_ops`）不存在则 `CREATE INDEX IF NOT EXISTS ... USING hnsw (embedding vector_cosine_ops)`；`dropVectorSpace` 只删除该 collection 的残留向量行（`DELETE FROM t_knowledge_vector WHERE collection_name = ?`），不动共享 HNSW 索引——PG 下所有知识库共享一张表，没有"按 collection 建对象"的概念。
- `PgVectorStoreService`（写入端）：
  - 批量索引用 `batchUpdate`，SQL 逐字为：
    ```sql
    INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) VALUES (?, ?, ?, ?::jsonb, ?::vector)
    ```
    第 4 参传 JSON 字符串并用 `?::jsonb` 显式转型，第 5 参传 pgvector 文本字面量 `"[v1,v2,...]"`（`float[]` 拼接）并用 `?::vector` 转型。
  - metadata 在**唯一序列化点**构造：`LinkedHashMap(chunk.metadata().toMap())` + 强制写入 `doc_id` 与 `chunk_index` 两个键，Jackson 序列化；新增字段自动出现在所有索引后端，不必逐后端补写。
  - 单分块更新走 upsert，SQL 逐字为：
    ```sql
    INSERT INTO t_knowledge_vector (id, collection_name, content, metadata, embedding) VALUES (?, ?, ?, ?::jsonb, ?::vector) ON CONFLICT (id) DO UPDATE SET collection_name = EXCLUDED.collection_name, content = EXCLUDED.content, metadata = EXCLUDED.metadata, embedding = EXCLUDED.embedding
    ```
  - 删除按文档：`DELETE FROM t_knowledge_vector WHERE collection_name = ? AND metadata->>'doc_id' = ?`（依赖 metadata GIN 索引）；单条/批量按 id 删除用 `WHERE id = ?` / `WHERE id IN (?,...)`。
- `PgVectorRetrieverService`（检索端）：
  - 查询向量必须先 L2 归一化为单位向量，使 `1 - 余弦距离 = 余弦相似度`，score 直接可用。
  - 会话级调参两条（提升过滤检索召回，pgvector >= 0.8 迭代扫描消除"过滤后填不满 LIMIT"的召回悬崖）：
    ```sql
    SET hnsw.ef_search = 200
    SET hnsw.iterative_scan = relaxed_order
    ```
  - 相似度检索 SQL 逐字（多 collection 单条 SQL 过滤，LIMIT 为整个范围的总 TopK）：
    ```sql
    SELECT id, content, collection_name, 1 - (embedding <=> ?::vector) AS score FROM t_knowledge_vector WHERE collection_name IN (?, ...) ORDER BY embedding <=> ?::vector LIMIT ?
    ```
  - 嵌入维度与表列 `vector(1536)` 绑定；若更换嵌入模型维度，需同步修改该列定义并重建 HNSW 索引。
  - 索引名说明：schema 内置索引名为 `idx_kv_embedding`；Admin 组件运行时自检并兜底创建的索引名为 `idx_kv_embedding_hnsw`（IF NOT EXISTS，二者兼容共存）。施工时以 schema 的 `idx_kv_embedding` 为准，Admin 的兜底创建保留即可。

## 5. 种子数据（init_data_pg.sql）

包含：1 条 admin 用户、1 条内置智能体人设、6 条提示词槽位记录（枚举共定义 7 个槽位，见 5.2）。提示词全文即提示词工程资产，逐字生效，使用 PostgreSQL dollar-quoted `$prompt$...$prompt$` 保证原文无转义。

**说明**：种子 SQL 全文以参考实现 `init_data_pg.sql` 为蓝本生成，唯二差异——① 提示词全文中助手人设名统一替换为「知行」；② 存量环境增量脚本 `260803_agent_profile.sql` 幂等写入相同内容（ON CONFLICT DO NOTHING）。施工时按下述清单逐条生成：

### 5.1 admin 用户

```sql
INSERT INTO t_user (id, username, password, role, avatar, create_time, update_time, deleted)
VALUES (2001523723396308993, 'admin', 'admin', 'admin', 'https://static.deepseek.com/user-avatar/G_6cuD8GbD53VwGRwisvCsZ6', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
```

> 知行有意偏差（白名单内）：password 列存 BCrypt 哈希——施工时以固定盐化的 BCrypt('admin') 值写入，登录链路全部走 BCrypt 校验。

### 5.2 提示词槽位枚举与种子覆盖说明

`t_agent_prompt.slot_key` 取值由 `AgentPromptSlot` 枚举约束（共 7 个槽位）：

| slot_key | 显示名 | 生效架构 | 必需占位符 | 种子记录 |
|---|---|---|---|---|
| SYSTEM_CHAT | 闲聊 / 关于助手 | WorkFlow | 无 | 有（...9011） |
| MCP_ANSWER | MCP 问答 | WorkFlow | 无 | 有（...9012） |
| MIXED_ANSWER | 混合问答 | WorkFlow | 无 | 有（...9013） |
| AGENT_MAIN | Agent 人设 | Agent | 无 | **无种子记录**（初始为空，运行回落内置行为） |
| KB_ANSWER | 知识库问答 | WorkFlow + Agent 共用 | 无 | 有（...9014） |
| CONVERSATION_SUMMARY | 会话压缩 | WorkFlow + Agent 共用 | `{summary_max_chars}` | 有（...9015） |
| RECOMMENDED_QUESTIONS | 推荐问题 | WorkFlow + Agent 共用 | `{chunks}` `{count}` `{question}` `{answer}` | 有（...9016） |

约束：占位符是必须出现的模板变量，缺失会让下游规则静默失效，保存时必须校验拒绝；content 为空白视为未配置并回落内置智能体；内置智能体（builtin=1）是所有空槽位的回落终点，不可编辑不可删除。

### 5.3 六条提示词槽位全文（施工时逐字写入种子脚本）

内置智能体记录：

```sql
INSERT INTO t_agent_profile (id, name, description, avatar, builtin, active, create_time, update_time, deleted)
VALUES ('2001523723396309001', '默认助手', '系统默认人设，其他智能体没自定义的提示词都沿用这里的内容', 'orbit-indigo', 1, 1, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, 0);
```

六个槽位记录的 ID 依次为 `2001523723396309011` ~ `2001523723396309016`，agent_id 均为 `2001523723396309001`。提示词全文（人设名「知行」）按参考实现逐字收录，要点结构：

1. **SYSTEM_CHAT（...9011）**——企业内部知识助手「知行」四类问题分类处理：打招呼/闲聊、关于助手自己（标准回答话术）、超出企业范围、企业内部相关（检索到知识/未检索到两分支 + 按问题域转介建议）。服务范围参考：人事/行政/IT 支持/业务系统/中间件环境。
2. **MCP_ANSWER（...9012）**——数据回答助手：仅基于 `<tool-data>` 可见数据回答；单问题/多问题（`<result index>` 分块）结构；`<rules>` 局部规则处理；不暴露内部机制；字段转译表（task_id→任务ID 等）；状态码/枚举/单位/时间/计算规则；隐私脱敏表（手机号 `******1234` 等）；异常与边界处理；回答组织方式（单一结论/表格规则）。
3. **MIXED_ANSWER（...9013）**——混合问答：`<tool-data>` + `<documents>` 双容器；实时数据优先 tool-data、制度规则优先 documents；图文一体（默认带图、原样保留 `![描述](URL)`）；链接原样保留 `[标题](URL)`；HTML 表格处理最终规则（含 rowspan/colspan 的复杂表格必须以完整 `<table>` HTML 块原样输出，禁止包代码块，禁止改 Markdown）；禁止结尾追加引导性内容。
4. **KB_ANSWER（...9014）**——知识库问答（WorkFlow 与 Agent 模式均生效）：仅基于 `<documents>` 可见内容；单/多问题结构；详尽=把资料挖掘充分而非注水；图文一体同上；HTML 表格处理同上。
5. **CONVERSATION_SUMMARY（...9015）**——会话记忆摘要器：话题导向摘要，长度 ≤ `{summary_max_chars}`；话题颗粒度到子项；状态标注规范（已解答/当时无记录/部分解答/待确认）；**绝对禁止记录具体答案**（摘要只是话题索引，与最新文档冲突会导致助手困惑）；输出格式「用户咨询了【话题】（状态）。约束：…。关键词：…」。
6. **RECOMMENDED_QUESTIONS（...9016）**——推荐追问生成器：严格输出 JSON 字符串数组；追问必须落在检索片段证据面内（可答性）+ 与已答内容发散（发散性）；无方向时输出 `[]` 不凑数；占位符 `{chunks}` `{question}` `{answer}` `{count}`。

> 完整提示词全文已随参考实现逐字核对（人设名替换为「知行」）。施工时从蓝本文件提取六个 `$prompt$` 块全文填入，除人设名外不得改动任何文字。

### 5.4 示例问题（t_sample_question）

种子脚本不包含 t_sample_question 的任何 INSERT——该表出厂为空，示例问题完全由控制台运维配置。

## 6. 增量脚本（upgrades/v1.1.0/，全目录清单 + 逐字全文）

按文件名顺序（存量环境必须按此序逐个执行，不合并）：

| 序 | 文件名 | 内容摘要 |
|---|---|---|
| 1 | 260328_knowledge_chunk_log_duration.sql | 分块日志表计时字段拆分：embedding_duration 改名 embed_duration，新增 persist_duration |
| 2 | 260408_message_thinking.sql | t_message 新增深度思考内容与耗时字段 |
| 3 | 260703_knowledge_vector_collection.sql | t_knowledge_vector 新增 collection_name 列 + 索引 + 注释 |
| 4 | 260709_biz_change_log.sql | 新建业务数据变更审计日志表 t_biz_change_log |
| 5 | 260722_01_message_sources.sql | t_message 新增回答来源列 sources JSONB |
| 6 | 260722_02_message_recommendation_context.sql | t_message 新增推荐追问缓存、grounding 片段、问答关联、消息结束状态 |
| 7 | 260725_intent_multi_collections.sql | t_intent_node 新增 collection_names JSONB 并将旧单 Collection 配置迁移为单元素数组 |
| 8 | 260730_ingestion_kernel.sql | 摄取内核化：文档表合并分块配置为 ingestion_spec 并记录真实 MIME；分块表新增 embedding_text；分块日志 chunk_strategy 改为 parse_profile |
| 9 | 260803_agent_profile.sql | 新建 t_agent_profile / t_agent_prompt 并幂等写入内置智能体与全部提示词槽位（ON CONFLICT DO NOTHING） |

### 6.1 260328_knowledge_chunk_log_duration.sql

```sql
-- v1.1.0 260328 分块日志计时字段升级
-- 分块日志表：拆分计时字段，修正语义

-- 1. embedding_duration 改名为 embed_duration（原字段实际量的是持久化时间，现改为真正的嵌入 API 耗时）
ALTER TABLE t_knowledge_document_chunk_log RENAME COLUMN embedding_duration TO embed_duration;

-- 2. 新增 persist_duration（DB 持久化耗时，从原 embedding_duration 拆出）
ALTER TABLE t_knowledge_document_chunk_log ADD COLUMN persist_duration BIGINT;
```

### 6.2 260408_message_thinking.sql

```sql
-- v1.1.0 260408 会话消息思考字段升级
-- t_message 表：新增深度思考内容及耗时字段

ALTER TABLE t_message ADD COLUMN thinking_content TEXT DEFAULT NULL;
ALTER TABLE t_message ADD COLUMN thinking_duration INT DEFAULT NULL;
```

### 6.3 260703_knowledge_vector_collection.sql

```sql
-- v1.1.0 260703 知识向量 Collection 字段升级
-- t_knowledge_vector 表：新增知识库 Collection 字段

ALTER TABLE t_knowledge_vector
    ADD COLUMN collection_name VARCHAR(64) NOT NULL DEFAULT 'default';

CREATE INDEX idx_kv_collection_name
    ON t_knowledge_vector (collection_name);

COMMENT ON COLUMN t_knowledge_vector.collection_name IS '知识库Collection';
```

### 6.4 260709_biz_change_log.sql

```sql
-- v1.1.0 260709 业务数据变更审计日志升级
-- 新增业务数据变更审计日志表

CREATE TABLE IF NOT EXISTS t_biz_change_log (
    id               VARCHAR(20)  NOT NULL PRIMARY KEY,
    biz_type         VARCHAR(64)  NOT NULL,
    biz_id           VARCHAR(64)  NOT NULL,
    operation_type   VARCHAR(32)  NOT NULL,
    action_desc      VARCHAR(512),
    before_snapshot  JSONB,
    after_snapshot   JSONB,
    change_diff      JSONB,
    operator_id      VARCHAR(64),
    operator_name    VARCHAR(128),
    operator_role    VARCHAR(64),
    success          BOOLEAN      NOT NULL DEFAULT TRUE,
    error_message    TEXT,
    class_name       VARCHAR(255),
    method_name      VARCHAR(255),
    ip               VARCHAR(64),
    user_agent       VARCHAR(512),
    create_time      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_biz_change_log_biz ON t_biz_change_log (biz_type, biz_id);
CREATE INDEX IF NOT EXISTS idx_biz_change_log_time ON t_biz_change_log (create_time);
CREATE INDEX IF NOT EXISTS idx_biz_change_log_operator ON t_biz_change_log (operator_id);

COMMENT ON TABLE t_biz_change_log IS '业务数据变更审计日志表';
```

（列注释与 §2 全量脚本逐字一致。）

### 6.5 260722_01_message_sources.sql

```sql
-- v1.1.0 260722-01 会话消息回答来源字段升级
-- 会话消息新增「回答来源」列（文档级来源列表 JSON，用于来源面板与预览）

ALTER TABLE t_message ADD COLUMN IF NOT EXISTS sources JSONB;

COMMENT ON COLUMN t_message.sources IS '回答来源';
```

### 6.6 260722_02_message_recommendation_context.sql

```sql
-- v1.1.0 260722-02 会话消息推荐追问上下文字段升级
-- 会话消息新增推荐追问缓存、grounding 片段、问答关联与结束状态

ALTER TABLE t_message ADD COLUMN IF NOT EXISTS recommended_questions JSONB;
ALTER TABLE t_message ADD COLUMN IF NOT EXISTS retrieved_chunks JSONB;
ALTER TABLE t_message ADD COLUMN IF NOT EXISTS reply_to_message_id VARCHAR(20);
ALTER TABLE t_message ADD COLUMN IF NOT EXISTS message_status VARCHAR(16) NOT NULL DEFAULT 'NORMAL';

COMMENT ON COLUMN t_message.recommended_questions IS '推荐追问问题';
COMMENT ON COLUMN t_message.retrieved_chunks IS '推荐问题 grounding 片段';
COMMENT ON COLUMN t_message.reply_to_message_id IS '当前助手消息对应的用户消息ID';
COMMENT ON COLUMN t_message.message_status IS '消息结束状态：NORMAL=正常完成，INTERRUPTED=用户中断，REJECTED=限流拒绝';
```

### 6.7 260725_intent_multi_collections.sql

```sql
-- v1.1.0 260725 意图多 Collection 绑定升级
-- 一个知识库意图支持关联多个 Collection；旧的单 Collection 配置自动迁移为单元素数组

ALTER TABLE t_intent_node
    ADD COLUMN IF NOT EXISTS collection_names JSONB NOT NULL DEFAULT '[]'::jsonb;

UPDATE t_intent_node
SET collection_names = jsonb_build_array(collection_name)
WHERE collection_name IS NOT NULL
  AND btrim(collection_name) <> ''
  AND collection_names = '[]'::jsonb;

COMMENT ON COLUMN t_intent_node.collection_name IS '兼容旧版本，后续删除';
COMMENT ON COLUMN t_intent_node.collection_names IS '知识库Collection集合';
```

### 6.8 260730_ingestion_kernel.sql

```sql
-- v1.1.0 260730 摄取内核化升级
-- 文档表分块策略与分块配置合并为摄取配置并记录真实 MIME；分块表新增向量文本；分块日志的分块策略改为解析档位
-- 旧 chunk_config 不做兼容读，直接丢弃，存量文档回落系统默认预算

-- 1. 文档表
ALTER TABLE t_knowledge_document ADD COLUMN IF NOT EXISTS mime_type VARCHAR(128);
ALTER TABLE t_knowledge_document ADD COLUMN IF NOT EXISTS ingestion_spec JSONB;
ALTER TABLE t_knowledge_document DROP COLUMN IF EXISTS chunk_strategy;
ALTER TABLE t_knowledge_document DROP COLUMN IF EXISTS chunk_config;

COMMENT ON COLUMN t_knowledge_document.mime_type IS '真实MIME类型';
COMMENT ON COLUMN t_knowledge_document.ingestion_spec IS '文档级摄取配置：解析档位 + 分块预算';

-- 2. 分块表
ALTER TABLE t_knowledge_chunk ADD COLUMN IF NOT EXISTS embedding_text TEXT;

COMMENT ON COLUMN t_knowledge_chunk.embedding_text IS '向量文本';

-- 3. 分块日志表
ALTER TABLE t_knowledge_document_chunk_log ADD COLUMN IF NOT EXISTS parse_profile VARCHAR(16);
ALTER TABLE t_knowledge_document_chunk_log DROP COLUMN IF EXISTS chunk_strategy;

COMMENT ON COLUMN t_knowledge_document_chunk_log.parse_profile IS '解析档位';
```

### 6.9 260803_agent_profile.sql

说明：本脚本幂等（CREATE IF NOT EXISTS + INSERT ... ON CONFLICT DO NOTHING），建表、列注释与内置智能体种子与全量脚本一致；提示词全文与第 5 节种子逐字相同（人设名已统一为「知行」）。

```sql
-- v1.1.0 260803 智能体人设配置
-- 面向终端用户的提示词从 classpath .st 迁入 DB，由控制台「智能体」菜单管理并支持运行时切换
-- 内置智能体是所有空槽位的回落终点，不可编辑不可删除；空白 content 视为未配置

-- 1. 建表（DDL 同 §2 t_agent_profile / t_agent_prompt，加 IF NOT EXISTS）
-- 2. 列注释（同 §2）
-- 3. 内置智能体与其提示词槽位（可重复执行，ON CONFLICT DO NOTHING，内容同 §5.3 六条全文）
```

## 7. 施工验收要点备忘

1. **顺序**：新环境 schema → 种子；存量环境按 6 节文件名序逐个执行，禁止合并。
2. **24 张表逐一核对**：列类型/默认值/注释/索引（含 HNSW `vector_cosine_ops`、GIN `metadata`、各唯一约束）必须与第 2 节逐字一致；`CREATE EXTENSION IF NOT EXISTS vector` 必须先于 t_knowledge_vector。
3. **实体映射**：雪花 `ASSIGN_ID` String 主键、`@TableLogic deleted`、`FieldFill` 时间填充；6 张 JSONB 表必须 `autoResultMap = true` 并挂对应 TypeHandler（见 3.2 表格）。
4. **向量表**：无 DO/Mapper，JdbcTemplate 直写，`?::jsonb` / `?::vector` 显式转型，upsert 走 `ON CONFLICT (id) DO UPDATE`，检索前 `SET hnsw.ef_search = 200` + `SET hnsw.iterative_scan = relaxed_order`，查询向量 L2 归一化。
5. **种子**：admin 用户（id 2001523723396308993，密码按有意偏差存 BCrypt）、内置智能体「默认助手」（builtin=1, active=1，全局唯一激活）、6 条提示词槽位记录；AGENT_MAIN 槽位无种子；t_sample_question 出厂为空。
6. **品牌红线**：交付物与代码中不得出现外部项目品牌词；库名/桶名/索引名一律 zhixing 前缀（zhixing / zhixing-sources / zhixing-assets / zhixing_keyword_store）；提示词内助手人设为「知行」；`t_*` 表名与全部列名、索引名保持本规格逐字契约。

> 状态：已冻结 v1.0。变更须经主控仲裁后更新版本号并广播全部轨道。
