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

import com.zhixing.rag.core.keyword.EsKeywordIndexService;
import com.zhixing.rag.core.keyword.EsKeywordRetrieverService;
import com.zhixing.rag.core.keyword.KeywordIndexService;
import com.zhixing.rag.core.keyword.KeywordRetrieverService;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 关键词检索 ES 装配（rag.keyword.type=es 条件装配）。
 */
@Configuration
@ConditionalOnProperty(name = "rag.keyword.type", havingValue = "es")
public class EsClientConfig {

    @Bean
    public KeywordIndexService esKeywordIndexService(KeywordProperties properties) {
        return new EsKeywordIndexService(properties);
    }

    @Bean
    public KeywordRetrieverService esKeywordRetrieverService(KeywordProperties properties) {
        return new EsKeywordRetrieverService(properties);
    }
}
