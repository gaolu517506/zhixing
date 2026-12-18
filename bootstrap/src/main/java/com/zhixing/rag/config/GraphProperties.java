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

package com.zhixing.rag.config;

import lombok.Data;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 知识图谱配置（rag.graph.*，config.md §6.2）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "rag.graph")
public class GraphProperties {

    /** 图谱后端总开关：none / lightrag */
    private String type = "none";

    private Lightrag lightrag = new Lightrag();

    /** 图谱后端嵌入模型标识 */
    private String embeddingModel = "qwen-emb-8b";

    @Data
    public static class Lightrag {
        private String baseUrl = "http://127.0.0.1:9621";
        private String queryMode = "hybrid";
    }
}
