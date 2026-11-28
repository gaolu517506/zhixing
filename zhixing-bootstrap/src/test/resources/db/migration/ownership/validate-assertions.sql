-- ============================================================
-- validate-assertions.sql —— V9 后断言：约束存在且 ACTIVE 无属主被数据库拒绝
-- ============================================================

DO $$
DECLARE
    actual INT;
BEGIN
    SELECT count(*) INTO actual
    FROM pg_constraint
    WHERE conrelid = 'agent_memory'::regclass
      AND conname IN ('chk_memory_status', 'chk_memory_active_owner');
    IF actual <> 2 THEN
        RAISE EXCEPTION 'validate: expected 2 memory constraints, found %', actual;
    END IF;
END $$;

DO $$
BEGIN
    BEGIN
        INSERT INTO agent_memory (id, content, status, user_id, source_session_id, created_at, updated_at)
        VALUES (42199, 'must-be-rejected', 'ACTIVE', NULL, NULL, now(), now());
        RAISE EXCEPTION 'validate: ACTIVE memory without user_id was accepted';
    EXCEPTION
        WHEN check_violation THEN
            NULL; -- 预期路径：数据库拒绝无属主的 ACTIVE 记忆
    END;
END $$;
