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

import io.milvus.v2.client.ConnectConfig;
import io.milvus.v2.client.MilvusClientV2;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Milvus 客户端装配（rag.vector.type=milvus 时启用；连接地址 milvus.uri）。
 */
@Configuration
@ConditionalOnProperty(name = "rag.vector.type", havingValue = "milvus")
public class MilvusConfig {

    @Bean
    public MilvusClientV2 milvusClient(@Value("${milvus.uri:http://localhost:19530}") String uri) {
        return new MilvusClientV2(ConnectConfig.builder().uri(uri).build());
    }
}
