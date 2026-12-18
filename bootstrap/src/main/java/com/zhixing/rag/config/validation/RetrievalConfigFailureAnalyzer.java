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

package com.zhixing.rag.config.validation;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * 把 {@link RetrievalConfigException} 渲染成 APPLICATION FAILED TO START 报告
 * （经 META-INF/spring.factories 注册），给出可操作的修正指引。
 */
public class RetrievalConfigFailureAnalyzer extends AbstractFailureAnalyzer<RetrievalConfigException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, RetrievalConfigException cause) {
        return new FailureAnalysis(
                "检索相关配置校验未通过：" + cause.getMessage(),
                "请修正 application.yaml（或对应环境变量/启动参数）中的 rag.search.* / rag.memory.* / rag.keyword.* / rag.graph.* 配置后再启动。",
                cause);
    }
}
