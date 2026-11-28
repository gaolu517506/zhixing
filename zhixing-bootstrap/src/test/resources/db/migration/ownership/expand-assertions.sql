-- ============================================================
-- expand-assertions.sql —— V8 后（每次 V8 执行后都可重放）断言
-- 任何断言失败都会 RAISE EXCEPTION 并让 psql --set=ON_ERROR_STOP=1 退出非 0。
-- ============================================================

DO $$
DECLARE
    actual BIGINT;
BEGIN
    -- 会话 4211：唯一 run 属主 421 → 回填
    SELECT user_id INTO actual FROM qa_session WHERE id = 4211;
    IF actual IS DISTINCT FROM 421 THEN
        RAISE EXCEPTION 'expand: session 4211 expected owner 421, got %', actual;
    END IF;

    -- 会话 4212：run 属主冲突 → 保持未归属
    SELECT user_id INTO actual FROM qa_session WHERE id = 4212;
    IF actual IS NOT NULL THEN
        RAISE EXCEPTION 'expand: conflicting session 4212 must stay unowned, got %', actual;
    END IF;

    -- run 42131：从属主会话 4213 继承
    SELECT user_id INTO actual FROM agent_run WHERE id = 42131;
    IF actual IS DISTINCT FROM 421 THEN
        RAISE EXCEPTION 'expand: run 42131 expected owner 421, got %', actual;
    END IF;

    -- run 42141：既有冲突 user_id=422 保留（不静默改派）
    SELECT user_id INTO actual FROM agent_run WHERE id = 42141;
    IF actual IS DISTINCT FROM 422 THEN
        RAISE EXCEPTION 'expand: conflicting run 42141 must keep 422, got %', actual;
    END IF;

    -- 记忆 42161：可追溯 → 回填 421
    SELECT user_id INTO actual FROM agent_memory WHERE id = 42161;
    IF actual IS DISTINCT FROM 421 THEN
        RAISE EXCEPTION 'expand: memory 42161 expected owner 421, got %', actual;
    END IF;

    -- 记忆 42162/42163：全部 QUARANTINED
    SELECT count(*) INTO actual
    FROM agent_memory
    WHERE id IN (42162, 42163) AND status <> 'QUARANTINED';
    IF actual <> 0 THEN
        RAISE EXCEPTION 'expand: % non-QUARANTINED memories among 42162/42163', actual;
    END IF;

    -- 不应有任何 ACTIVE 且无属主的记忆
    SELECT count(*) INTO actual FROM agent_memory WHERE status = 'ACTIVE' AND user_id IS NULL;
    IF actual <> 0 THEN
        RAISE EXCEPTION 'expand: found % ACTIVE memories without owner', actual;
    END IF;
END $$;
