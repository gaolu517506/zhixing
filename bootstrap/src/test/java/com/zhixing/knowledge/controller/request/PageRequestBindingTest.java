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

package com.zhixing.knowledge.controller.request;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.MutablePropertyValues;
import org.springframework.web.bind.ServletRequestDataBinder;

import com.zhixing.rag.controller.request.QueryTermMappingPageRequest;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.mock.web.MockHttpServletRequest;

/**
 * 分页请求对象绑定测试（endpoints.md §0.10）：继承 Page 按 GET query 绑定，
 * 通用参数 current（默认 1）/ size（默认 10），业务字段随对象绑定。
 */
class PageRequestBindingTest {

    private static <T> T bind(Class<T> type, String... query) {
        MockHttpServletRequest servletRequest = new MockHttpServletRequest();
        for (int i = 0; i + 1 < query.length; i += 2) {
            servletRequest.addParameter(query[i], query[i + 1]);
        }
        ServletRequestDataBinder binder = new ServletRequestDataBinder(
                org.springframework.beans.BeanUtils.instantiateClass(type), "request");
        binder.bind(servletRequest);
        @SuppressWarnings("unchecked")
        T target = (T) binder.getTarget();
        return target;
    }

    @Test
    @DisplayName("知识库分页请求：绑定 current/size/name；不带参数时默认 current=1 size=10")
    void knowledgeBasePageRequestBindsQuery() {
        KnowledgeBasePageRequest request = bind(KnowledgeBasePageRequest.class,
                "current", "3", "size", "25", "name", "合同");

        assertThat(request.getCurrent()).isEqualTo(3);
        assertThat(request.getSize()).isEqualTo(25);
        assertThat(request.getName()).isEqualTo("合同");

        KnowledgeBasePageRequest defaults = bind(KnowledgeBasePageRequest.class);
        assertThat(defaults.getCurrent()).isEqualTo(1);
        assertThat(defaults.getSize()).isEqualTo(10);
    }

    @Test
    @DisplayName("文档分页请求：绑定 status/keyword 业务字段")
    void knowledgeDocumentPageRequestBindsQuery() {
        KnowledgeDocumentPageRequest request = bind(KnowledgeDocumentPageRequest.class,
                "current", "2", "size", "8", "status", "success", "keyword", "白皮书");

        assertThat(request.getCurrent()).isEqualTo(2);
        assertThat(request.getSize()).isEqualTo(8);
        assertThat(request.getStatus()).isEqualTo("success");
        assertThat(request.getKeyword()).isEqualTo("白皮书");
    }

    @Test
    @DisplayName("分块分页请求：绑定 enabled 整型过滤字段")
    void knowledgeChunkPageRequestBindsQuery() {
        KnowledgeChunkPageRequest request = bind(KnowledgeChunkPageRequest.class,
                "current", "4", "size", "5", "enabled", "1");

        assertThat(request.getCurrent()).isEqualTo(4);
        assertThat(request.getSize()).isEqualTo(5);
        assertThat(request.getEnabled()).isEqualTo(1);
    }

    @Test
    @DisplayName("词映射分页请求（跨包例外）：绑定 keyword")
    void queryTermMappingPageRequestBindsQuery() {
        QueryTermMappingPageRequest request = bind(QueryTermMappingPageRequest.class,
                "current", "7", "size", "15", "keyword", "术语");

        assertThat(request.getCurrent()).isEqualTo(7);
        assertThat(request.getSize()).isEqualTo(15);
        assertThat(request.getKeyword()).isEqualTo("术语");
    }
}
