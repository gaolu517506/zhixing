/*
 * Copyright 2026 the zhixing authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.zhixing.knowledge.schedule;

import java.sql.Timestamp;
import java.util.Date;

import lombok.RequiredArgsConstructor;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 调度锁管理器（双锁语义）：行级原子锁（lock_owner + lock_until 条件 UPDATE 争抢，
 * 过期租约自动可被抢占）+ 租约续期（长任务 renew 防被抢占）；全部参数化 SQL。
 */
@Component
@RequiredArgsConstructor
public class ScheduleLockManager {

    private final JdbcTemplate jdbcTemplate;

    /**
     * 抢占调度行锁：仅当无持有者或租约已过期时成功。
     */
    public boolean tryLock(String scheduleId, String owner, int leaseSeconds) {
        Timestamp now = new Timestamp(System.currentTimeMillis());
        Timestamp until = new Timestamp(System.currentTimeMillis() + leaseSeconds * 1000L);
        int rows = jdbcTemplate.update(
                "UPDATE t_knowledge_document_schedule SET lock_owner = ?, lock_until = ?, update_time = ? "
                        + "WHERE id = ? AND (lock_owner IS NULL OR lock_until IS NULL OR lock_until < ?)",
                owner, until, now, scheduleId, now);
        return rows == 1;
    }

    /**
     * 租约续期：仅持有者可续。
     */
    public boolean renew(String scheduleId, String owner, int leaseSeconds) {
        Timestamp until = new Timestamp(System.currentTimeMillis() + leaseSeconds * 1000L);
        int rows = jdbcTemplate.update(
                "UPDATE t_knowledge_document_schedule SET lock_until = ? WHERE id = ? AND lock_owner = ?",
                until, scheduleId, owner);
        return rows == 1;
    }

    /**
     * 释放锁：仅持有者可释放（设置过期即可，owner 清空）。
     */
    public void unlock(String scheduleId, String owner) {
        jdbcTemplate.update(
                "UPDATE t_knowledge_document_schedule SET lock_owner = NULL, lock_until = NULL "
                        + "WHERE id = ? AND lock_owner = ?",
                scheduleId, owner);
    }

    /**
     * 当前租约快照（测试/诊断用）。
     */
    public Date lockUntil(String scheduleId) {
        Timestamp until = jdbcTemplate.queryForObject(
                "SELECT lock_until FROM t_knowledge_document_schedule WHERE id = ?",
                Timestamp.class, scheduleId);
        return until;
    }
}
