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

import com.zhixing.rag.core.vector.VectorStoreService;
import com.zhixing.rag.core.vector.decorator.GraphSyncingVectorStoreService;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 图谱同步装饰装配（rag.graph.type=lightrag 条件装配）：把容器内 VectorStoreService
 * 包一层 GraphSyncingVectorStoreService（同步钩子由窗口 7 图谱模块接入时提供）。
 */
@Component
@ConditionalOnProperty(name = "rag.graph.type", havingValue = "lightrag")
public class GraphSyncVectorStorePostProcessor implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof VectorStoreService service && !(bean instanceof GraphSyncingVectorStoreService)) {
            return new GraphSyncingVectorStoreService(service, null);
        }
        return bean;
    }
}
