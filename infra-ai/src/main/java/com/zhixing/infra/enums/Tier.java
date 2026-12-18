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

package com.zhixing.infra.enums;

/**
 * 模型档位（config.md §5.4 ai.chat.tiers 三档）：fast 短平快任务（5s 首包边界）、
 * standard 常规问答（30s）、deep 深度思考（120s）。
 */
public enum Tier {

    /**
     * 快档：意图分类/标题生成等轻任务。
     */
    FAST,

    /**
     * 标准档：常规问答默认档。
     */
    STANDARD,

    /**
     * 深度档：深度思考问答。
     */
    DEEP;

    /**
     * 配置键名（ai.chat.tiers 键，小写）。
     */
    public String configKey() {
        return name().toLowerCase();
    }

    /**
     * 配置键解析（不区分大小写；未知值抛 IllegalArgumentException fail-fast）。
     */
    public static Tier fromConfigKey(String value) {
        for (Tier tier : values()) {
            if (tier.configKey().equalsIgnoreCase(value)) {
                return tier;
            }
        }
        throw new IllegalArgumentException("未知档位配置键: " + value);
    }
}
