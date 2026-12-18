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

package com.zhixing.knowledge.config;

import com.zhixing.framework.mq.producer.DelegatingTransactionListener;
import com.zhixing.knowledge.mq.KnowledgeDocumentChunkTransactionChecker;
import com.zhixing.knowledge.service.impl.KnowledgeDocumentServiceImpl;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 知识域 MQ 装配：把分块事务回查器按 topic 注册到框架委托监听器
 * （framework-api §8.3：回查依赖提前 registerChecker 注册）。
 */
@Configuration
public class KnowledgeMqConfiguration {

    @Bean
    public CommandLineRunner knowledgeTransactionCheckerRegistrar(
            DelegatingTransactionListener transactionListener,
            KnowledgeDocumentChunkTransactionChecker chunkChecker) {
        return args -> transactionListener.registerChecker(
                KnowledgeDocumentServiceImpl.CHUNK_TOPIC, chunkChecker);
    }
}
