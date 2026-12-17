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
 * 可路由模型供应商（config.md §5.1 ai.providers 四家）：
 * 扩展示例供应商（聚合网关/本地推理）不在配置段、不可路由，经客户端类常量字符串标识，
 * 不入本枚举。
 */
public enum ModelProvider {

    /**
     * 阿里云百炼（qwen 系：chat/embedding/rerank/vlm 全能力）。
     */
    BAILIAN,

    /**
     * SiliconFlow（chat/embedding）。
     */
    SILICONFLOW,

    /**
     * DeepSeek（chat）。
     */
    DEEPSEEK,

    /**
     * 智谱（chat）。
     */
    ZHIPU;

    /**
     * 配置键名（ai.providers 键，小写）。
     */
    public String configKey() {
        return name().toLowerCase();
    }

    /**
     * 配置键解析（不区分大小写；未知值抛 IllegalArgumentException fail-fast）。
     */
    public static ModelProvider fromConfigKey(String value) {
        for (ModelProvider provider : values()) {
            if (provider.configKey().equalsIgnoreCase(value)) {
                return provider;
            }
        }
        throw new IllegalArgumentException("未知供应商配置键: " + value);
    }
}
