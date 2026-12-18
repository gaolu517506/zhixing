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

package com.zhixing.ingestion.engine;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * 节点输出提取器：从节点输出表（Map）安全提取下游所需字段
 * （顶层键 / 嵌套点路径 / 字符串列表 / 摘要描述）。
 */
@Component
public class NodeOutputExtractor {

    /**
     * 按顶层键提取；缺失返回 null。
     */
    public Object extract(Map<String, Object> output, String key) {
        return output == null ? null : output.get(key);
    }

    /**
     * 按点路径提取（如 "document.fileName"）；缺失返回 null。
     */
    public Object extractByPath(Map<String, Object> output, String path) {
        if (output == null || path == null) {
            return null;
        }
        Object current = output;
        for (String segment : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }
            current = map.get(segment);
        }
        return current;
    }

    /**
     * 提取字符串列表（缺失/类型不符返回空列表）。
     */
    public List<String> extractStringList(Map<String, Object> output, String key) {
        Object value = extract(output, key);
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    result.add(String.valueOf(item));
                }
            }
        }
        return result;
    }

    /**
     * 以字符串形式提取（缺失返回 defaultValue）。
     */
    public String extractString(Map<String, Object> output, String key, String defaultValue) {
        Object value = extract(output, key);
        return value == null ? defaultValue : String.valueOf(value);
    }
}
