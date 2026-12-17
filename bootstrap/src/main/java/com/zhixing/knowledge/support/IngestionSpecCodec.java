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

package com.zhixing.knowledge.support;

import cn.hutool.json.JSONUtil;
import com.zhixing.core.ingest.IngestionSpec;

/**
 * 摄取配置编解码器：t_knowledge_document.ingestion_spec JSON 列 ↔ 结构化对象，
 * JSON 编解码单点（DAO 边界外仍持对象）。
 */
public final class IngestionSpecCodec {

    private IngestionSpecCodec() {
    }

    /**
     * 反序列化（null/空白/非法 JSON 返回 null，由调用方回退系统默认预算）。
     */
    public static IngestionSpec decode(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSONUtil.toBean(json, IngestionSpec.class);
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 序列化（null 安全）。
     */
    public static String encode(IngestionSpec spec) {
        return spec == null ? null : JSONUtil.toJsonStr(spec);
    }
}
