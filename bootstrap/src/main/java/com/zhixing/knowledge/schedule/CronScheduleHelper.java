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

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;

import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;

/**
 * Cron 表达式辅助：解析校验与下次触达时间计算（Spring CronExpression，6 字段标准）。
 */
@Component
public class CronScheduleHelper {

    /**
     * 计算 from 之后的下次触发时间；非法表达式返回 null。
     */
    public Date nextTime(String cronExpr, Date from) {
        if (cronExpr == null || cronExpr.isBlank()) {
            return null;
        }
        try {
            CronExpression expression = CronExpression.parse(cronExpr.trim());
            Instant base = (from == null ? new Date() : from).toInstant();
            java.time.LocalDateTime next = expression.next(
                    java.time.LocalDateTime.ofInstant(base, ZoneId.systemDefault()));
            return next == null ? null
                    : Date.from(next.atZone(ZoneId.systemDefault()).toInstant());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * 表达式是否合法。
     */
    public boolean isValid(String cronExpr) {
        if (cronExpr == null || cronExpr.isBlank()) {
            return false;
        }
        try {
            CronExpression.parse(cronExpr.trim());
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 相邻两次触发间隔是否小于 minSeconds（供定时拉取最小周期校验，语义与参考实现一致）。
     */
    public boolean isIntervalLessThan(String cronExpr, Date from, long minSeconds) {
        if (cronExpr == null || cronExpr.isBlank() || from == null) {
            return true;
        }
        try {
            CronExpression expression = CronExpression.parse(cronExpr.trim());
            LocalDateTime fromTime = LocalDateTime.ofInstant(from.toInstant(), ZoneId.systemDefault());
            LocalDateTime first = expression.next(fromTime);
            if (first == null) {
                return true;
            }
            LocalDateTime second = expression.next(first);
            if (second == null) {
                return true;
            }
            return Duration.between(first, second).getSeconds() < minSeconds;
        } catch (IllegalArgumentException ex) {
            return true;
        }
    }
}
