-- ============================================================
-- V8__user_ownership_expand.sql —— 用户对话归属与长期记忆隔离（expand）
-- 可重复执行：只回填唯一可证明的属主；无法证明属主的记忆永久隔离，不在重跑时复活。
-- 已有数据库发布顺序：V8 → 部署隔离代码 → 重跑 V8 → 数据核查 → V9 → 显式重开记忆。
-- ============================================================

ALTER TABLE agent_memory ADD COLUMN IF NOT EXISTS user_id BIGINT;

CREATE INDEX IF NOT EXISTS idx_session_user ON qa_session(user_id, id DESC);
CREATE INDEX IF NOT EXISTS idx_run_user ON agent_run(user_id, id DESC);
CREATE INDEX IF NOT EXISTS idx_run_session_user ON agent_run(session_id, user_id);
CREATE INDEX IF NOT EXISTS idx_trace_biz ON trace_run(biz_type, biz_id, id DESC);
CREATE INDEX IF NOT EXISTS idx_memory_user_status ON agent_memory(user_id, status, updated_at DESC);

-- 会话：仅当全部非空 Run 候选恰好指向同一个真实用户时回填。冲突或零候选保持未归属。
WITH unique_run_owners AS (
    SELECT session_id, MIN(user_id) AS user_id
    FROM agent_run
    WHERE session_id IS NOT NULL AND user_id IS NOT NULL
    GROUP BY session_id
    HAVING COUNT(DISTINCT user_id) = 1
)
UPDATE qa_session s
SET user_id = u.user_id
FROM unique_run_owners u
JOIN auth_user au ON au.id = u.user_id
WHERE s.id = u.session_id
  AND s.user_id IS NULL;

-- Run：只继承明确属主会话；已有冲突值保留给运维核查，普通访问会通过一致性查询拒绝。
UPDATE agent_run r
SET user_id = s.user_id
FROM qa_session s
JOIN auth_user au ON au.id = s.user_id
WHERE r.session_id = s.id
  AND r.user_id IS NULL;

-- 记忆：只经明确属主会话回填。QUARANTINED 不参与重跑回填，避免后续数据修复意外复活历史记忆。
UPDATE agent_memory m
SET user_id = s.user_id
FROM qa_session s
JOIN auth_user au ON au.id = s.user_id
WHERE m.source_session_id = s.id
  AND m.user_id IS NULL
  AND m.status <> 'QUARANTINED';

-- 无属主、孤儿、来源会话无主或与既有 user_id 冲突的记忆全部隔离；保留内容供离线核查。
UPDATE agent_memory m
SET status = 'QUARANTINED', updated_at = now()
WHERE m.status <> 'QUARANTINED'
  AND (
      m.user_id IS NULL
      OR NOT EXISTS (
          SELECT 1
          FROM qa_session s
          JOIN auth_user au ON au.id = s.user_id
          WHERE s.id = m.source_session_id
            AND s.user_id = m.user_id
      )
  );
