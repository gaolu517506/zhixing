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

package com.zhixing.ingestion.domain.pipeline;

import java.util.Map;

import com.zhixing.ingestion.domain.enums.IngestionNodeType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 节点配置（流水线定义的有序节点项）：nodeId/nodeType/settings(JSON Map)/
 * condition(JSON Map)/nextNodeId；nextNodeId 为 null 表示链尾。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NodeConfig {

    /** 节点标识（流水线内唯一） */
    private String nodeId;

    /** 节点类型 */
    private IngestionNodeType nodeType;

    /** 节点配置（settings_json 反序列化后的 Map） */
    private Map<String, Object> settings;

    /** 执行条件（condition_json 反序列化后的 Map，可空） */
    private Map<String, Object> condition;

    /** 下一个节点 ID（null = 链尾） */
    private String nextNodeId;

    /**
     * settings 强类型读取辅助。
     */
    @SuppressWarnings("unchecked")
    public <T> T setting(String key, Class<T> type, T defaultValue) {
        if (settings == null) {
            return defaultValue;
        }
        Object value = settings.get(key);
        if (value == null) {
            return defaultValue;
        }
        return type.isInstance(value) ? (T) value : defaultValue;
    }
}
