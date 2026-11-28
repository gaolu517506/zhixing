-- ============================================================
-- legacy-fixture.sql —— V8 前的脏数据形态（迁移验证专用）
-- 覆盖：唯一候选回填 / 冲突不回填 / 孤儿 / 无主会话 / 记忆四类来源
-- ============================================================

INSERT INTO auth_user (id, username, password_hash, status, system_role)
VALUES (421, 'migration-owner-a', 'x', 'ACTIVE', 'USER'),
       (422, 'migration-owner-b', 'x', 'ACTIVE', 'USER')
ON CONFLICT (id) DO NOTHING;

-- 会话 1：无 user_id，但全部 run 都属于用户 421 → 唯一候选，应回填
INSERT INTO qa_session (id, title, user_id, created_at, updated_at)
VALUES (4211, 'unique-owner-session', NULL, now(), now());
INSERT INTO agent_run (id, session_id, user_id, input, status, created_at, updated_at)
VALUES (42111, 4211, 421, 'r1', 'COMPLETED', now(), now()),
       (42112, 4211, 421, 'r2', 'COMPLETED', now(), now());

-- 会话 2：无 user_id，run 候选有 421 与 422 两个 → 冲突，保持未归属
INSERT INTO qa_session (id, title, user_id, created_at, updated_at)
VALUES (4212, 'conflict-session', NULL, now(), now());
INSERT INTO agent_run (id, session_id, user_id, input, status, created_at, updated_at)
VALUES (42121, 4212, 421, 'r1', 'COMPLETED', now(), now()),
       (42122, 4212, 422, 'r2', 'COMPLETED', now(), now());

-- 会话 3：明确属于 421，其下孤儿 run（无 user_id）→ 应继承
INSERT INTO qa_session (id, title, user_id, created_at, updated_at)
VALUES (4213, 'owned-session', 421, now(), now());
INSERT INTO agent_run (id, session_id, user_id, input, status, created_at, updated_at)
VALUES (42131, 4213, NULL, 'orphan-run', 'COMPLETED', now(), now());

-- 会话 4：明确属于 421，其下 run 已带冲突 user_id=422 → run 保持冲突值不回填
INSERT INTO qa_session (id, title, user_id, created_at, updated_at)
VALUES (4214, 'owned-session-conflict-run', 421, now(), now());
INSERT INTO agent_run (id, session_id, user_id, input, status, created_at, updated_at)
VALUES (42141, 4214, 422, 'conflicting-run', 'COMPLETED', now(), now());

-- Trace：QA 指向已归属会话；AGENT 指向 4213 会话且 run 42131 同归属；INGEST 无会话
INSERT INTO trace_run (id, biz_type, biz_id, status, created_at)
VALUES (42151, 'QA', 4213, 'COMPLETED', now()),
       (42152, 'AGENT', 42131, 'COMPLETED', now()),
       (42153, 'INGEST', 999999, 'COMPLETED', now());

-- 记忆三类（pre-V8 无 user_id 列）：
--   42161 source=4213（属主 421）→ 回填 421
--   42162 source=NULL            → QUARANTINED
--   42163 source=4212（冲突会话，未归属）→ QUARANTINED
INSERT INTO agent_memory (id, content, status, source_session_id, created_at, updated_at)
VALUES (42161, 'traceable-memory', 'ACTIVE', 4213, now(), now()),
       (42162, 'orphan-memory', 'ACTIVE', NULL, now(), now()),
       (42163, 'unowned-source-memory', 'ACTIVE', 4212, now(), now());
