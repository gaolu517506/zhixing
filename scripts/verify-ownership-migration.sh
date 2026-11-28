#!/usr/bin/env bash
# ============================================================
# verify-ownership-migration.sh —— 用户归属迁移独立验证
# 在 scratch 数据库中依次执行：
#   V1–V7 → legacy fixture → V8 → V8（幂等）→ expand 断言
#   → V9 → validate 断言 → 清理
# 用法：PG_URL=postgresql://postgres:postgres@127.0.0.1:5432/postgres ./scripts/verify-ownership-migration.sh
# ============================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DB_DIR="$ROOT/zhixing-bootstrap/src/main/resources/db"
TEST_DIR="$ROOT/zhixing-bootstrap/src/test/resources/db/migration/ownership"

PG_URL="${PG_URL:-postgresql://postgres:postgres@127.0.0.1:5432/postgres}"
# 基础 URL 去掉末尾数据库名段，再拼接 scratch 库名
PG_BASE_URL="${PG_URL%/*}"
SCRATCH_DB="zhixing_ownership_verify_$$"

cleanup() {
    psql "$PG_URL" --set=ON_ERROR_STOP=1 -c "DROP DATABASE IF EXISTS $SCRATCH_DB" >/dev/null 2>&1 || true
}
trap cleanup EXIT

run_sql() {
    psql "$PG_BASE_URL/$SCRATCH_DB" --set=ON_ERROR_STOP=1 --quiet -f "$1" >/dev/null
}

echo "[migration] scratch database: $SCRATCH_DB"
psql "$PG_URL" --set=ON_ERROR_STOP=1 --quiet -c "CREATE DATABASE $SCRATCH_DB" >/dev/null

for f in "$DB_DIR"/V1__init.sql "$DB_DIR"/V2__agent.sql "$DB_DIR"/V3__memory.sql \
         "$DB_DIR"/V4__auth.sql "$DB_DIR"/V5__m2.sql "$DB_DIR"/V6__org.sql "$DB_DIR"/V7__intent_route.sql; do
    echo "[migration] apply $(basename "$f")"
    run_sql "$f"
done

echo "[migration] apply legacy fixture"
run_sql "$TEST_DIR/legacy-fixture.sql"

echo "[migration] apply V8 (first pass)"
run_sql "$DB_DIR/V8__user_ownership_expand.sql"

echo "[migration] apply V8 (idempotency pass)"
run_sql "$DB_DIR/V8__user_ownership_expand.sql"

echo "[migration] assert expand invariants"
run_sql "$TEST_DIR/expand-assertions.sql"

echo "[migration] apply V9"
run_sql "$DB_DIR/V9__user_ownership_validate.sql"

echo "[migration] assert validate invariants"
run_sql "$TEST_DIR/validate-assertions.sql"

echo "[migration] OK — expand idempotent, conflicts quarantined, ACTIVE owner constraint enforced"
