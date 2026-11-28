-- ============================================================
-- V9__user_ownership_validate.sql —— 长期记忆归属约束（validate）
-- 仅在 V8 回填与隔离核查通过后执行；长期记忆仍须由部署配置显式重开。
-- ============================================================

ALTER TABLE agent_memory
    ADD CONSTRAINT chk_memory_status
    CHECK (status IN ('ACTIVE', 'SUPERSEDED', 'RETRACTED', 'QUARANTINED')) NOT VALID;
ALTER TABLE agent_memory VALIDATE CONSTRAINT chk_memory_status;

ALTER TABLE agent_memory
    ADD CONSTRAINT chk_memory_active_owner
    CHECK (status <> 'ACTIVE' OR user_id IS NOT NULL) NOT VALID;
ALTER TABLE agent_memory VALIDATE CONSTRAINT chk_memory_active_owner;
