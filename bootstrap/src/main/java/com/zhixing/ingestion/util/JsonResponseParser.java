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

package com.zhixing.ingestion.util;

import java.util.Map;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;

import org.springframework.stereotype.Component;

/**
 * JSON 响应解析辅助：安全解析 JSON 串、按路径取值（飞书等 API 的 code/data 结构读取）。
 */
@Component
public class JsonResponseParser {

    /**
     * 解析为 JSONObject；非法 JSON 返回 null 不抛。
     */
    public JSONObject parse(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSONUtil.parseObj(json);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 按点路径取字符串值；缺失返回 defaultValue。
     */
    public String getString(JSONObject json, String path, String defaultValue) {
        if (json == null || path == null) {
            return defaultValue;
        }
        Object value = json.getByPath(path);
        return value == null ? defaultValue : String.valueOf(value);
    }

    /**
     * 按点路径取字符串值；缺失返回 null。
     */
    public String getString(JSONObject json, String path) {
        return getString(json, path, null);
    }

    /**
     * JSONObject 转普通 Map（嵌套保留）。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> toMap(JSONObject json) {
        return json == null ? Map.of() : json;
    }
}
