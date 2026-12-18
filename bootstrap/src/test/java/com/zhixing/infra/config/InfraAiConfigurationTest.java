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

package com.zhixing.infra.config;

import java.util.List;

import com.zhixing.infra.chat.LLMService;
import com.zhixing.infra.chat.RoutingLLMService;
import com.zhixing.infra.embedding.EmbeddingService;
import com.zhixing.infra.embedding.RoutingEmbeddingService;
import com.zhixing.infra.rerank.RerankService;
import com.zhixing.infra.rerank.RoutingRerankService;
import com.zhixing.infra.token.TokenCounterService;
import com.zhixing.infra.vlm.RoutingVlmService;
import com.zhixing.infra.vlm.VlmService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindingPostProcessor;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * infra-ai 装配层测试：真实 refresh Spring 容器（AnnotationConfigApplicationContext +
 * application.yaml 属性源 + 配置绑定后处理器），断言 5 个服务 Bean 可解析且类型正确、
 * 不暴露客户端/线程池 Bean（防与窗口 7 ThreadPoolExecutorConfig 冲突）。
 */
class InfraAiConfigurationTest {

    private AnnotationConfigApplicationContext context;

    @BeforeEach
    void setUp() throws Exception {
        context = new AnnotationConfigApplicationContext();
        List<PropertySource<?>> sources = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yaml"));
        for (PropertySource<?> source : sources) {
            context.getEnvironment().getPropertySources().addLast(source);
        }
        ConfigurationPropertiesBindingPostProcessor.register(context);
        context.register(AIModelProperties.class, InfraAiConfiguration.class);
        context.refresh();
    }

    @AfterEach
    void tearDown() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    @DisplayName("五个服务 Bean 全部可解析且类型正确")
    void fiveServiceBeansResolvable() {
        assertThat(context.getBean(LLMService.class)).isInstanceOf(RoutingLLMService.class);
        EmbeddingService embedding = context.getBean(EmbeddingService.class);
        assertThat(embedding).isInstanceOf(RoutingEmbeddingService.class);
        assertThat(embedding.dimension()).isEqualTo(1536);
        assertThat(context.getBean(RerankService.class)).isInstanceOf(RoutingRerankService.class);
        assertThat(context.getBean(VlmService.class)).isInstanceOf(RoutingVlmService.class);
        assertThat(context.getBean(TokenCounterService.class)).isNotNull();
    }

    @Test
    @DisplayName("不暴露客户端/线程池 Bean（客户端由 Routing 服务内部持有）")
    void noClientOrPoolBeansExposed() {
        assertThat(context.getBeanNamesForType(com.zhixing.infra.chat.ChatClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(com.zhixing.infra.embedding.EmbeddingClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(com.zhixing.infra.rerank.RerankClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(java.util.concurrent.ExecutorService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(com.zhixing.infra.chat.StreamAsyncExecutor.class)).isEmpty();
    }

    @Test
    @DisplayName("空白 API key 不阻断装配（客户端空白 key 不带鉴权头）")
    void blankApiKeyDoesNotBlockStartup() {
        // setUp 在环境无 BAILIAN_API_KEY 等变量时已 refresh 成功——此处显式断言配置值形态
        AIModelProperties properties = context.getBean(AIModelProperties.class);
        assertThat(properties.getProviders().getBailian()).isNotNull();
        assertThat(properties.getChat().getCandidates()).isNotEmpty();
    }
}
