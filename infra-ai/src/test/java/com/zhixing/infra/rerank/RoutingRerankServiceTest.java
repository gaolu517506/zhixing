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

package com.zhixing.infra.rerank;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.zhixing.framework.exception.RemoteException;
import com.zhixing.infra.rerank.RerankClient.Result;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 重排路由服务断言（IA-4 票面点名：noop 兜底路由）——真实候选成功用真实结果、
 * 失败降级到 noop（原序 topN score 0）、noop 缺位防御亦不中断检索管线。
 */
class RoutingRerankServiceTest {

    private static final List<String> DOCS = List.of("文档A", "文档B", "文档C");

    @Test
    void primaryCandidateSuccessSkipsNoop() {
        RerankClient real = new RerankClient() {
            @Override
            public String provider() {
                return "bailian";
            }

            @Override
            public List<Result> rerank(String query, List<String> documents, int topN) {
                return List.of(new Result(2, 0.9f), new Result(0, 0.4f));
            }
        };
        RoutingRerankService service = new RoutingRerankService(
                List.of(real, new NoopRerankClient()));
        List<Result> results = service.rerank("查询", DOCS, 2);
        assertEquals(2, results.size());
        assertEquals(2, results.get(0).index(), "真实重排结果按相关性降序");
        assertEquals(0.9f, results.get(0).score());
    }

    @Test
    void realCandidateFailureFallsBackToNoop() {
        RerankClient broken = new RerankClient() {
            @Override
            public String provider() {
                return "bailian";
            }

            @Override
            public List<Result> rerank(String query, List<String> documents, int topN) {
                throw new RemoteException("bailian rerank 不可用");
            }
        };
        RoutingRerankService service = new RoutingRerankService(
                List.of(broken, new NoopRerankClient()));
        List<Result> results = service.rerank("查询", DOCS, 2);
        assertEquals(2, results.size(), "noop 兜底：截取原序前 topN");
        assertEquals(0, results.get(0).index());
        assertEquals(1, results.get(1).index());
        assertEquals(0.0f, results.get(0).score(), "兜底信号 score 恒 0");
    }

    @Test
    void noopIsNotInvokedWhenRealSucceeds() {
        List<String> calls = new ArrayList<>();
        RerankClient real = new RerankClient() {
            @Override
            public String provider() {
                return "bailian";
            }

            @Override
            public List<Result> rerank(String query, List<String> documents, int topN) {
                calls.add("real");
                return List.of(new Result(0, 0.5f));
            }
        };
        RerankClient noop = new RerankClient() {
            @Override
            public String provider() {
                return "noop";
            }

            @Override
            public List<Result> rerank(String query, List<String> documents, int topN) {
                calls.add("noop");
                return List.of(new Result(0, 0f));
            }
        };
        new RoutingRerankService(List.of(real, noop)).rerank("查询", DOCS, 1);
        assertEquals(List.of("real"), calls, "真实候选成功不应触达 noop");
    }

    @Test
    void allFailedWithoutNoopStillReturnsOriginalOrder() {
        RerankClient broken = new RerankClient() {
            @Override
            public String provider() {
                return "bailian";
            }

            @Override
            public List<Result> rerank(String query, List<String> documents, int topN) {
                throw new RemoteException("不可用");
            }
        };
        RoutingRerankService service = new RoutingRerankService(List.of(broken));
        List<Result> results = service.rerank("查询", DOCS, 2);
        assertEquals(2, results.size(), "装配缺漏 noop 的防御：服务自身原序兜底，管线不中断");
        assertEquals(0, results.get(0).index());
        assertEquals(1, results.get(1).index());
    }

    @Test
    void noopClientSemantics() {
        NoopRerankClient noop = new NoopRerankClient();
        assertEquals("noop", noop.provider());
        List<Result> results = noop.rerank("查询", DOCS, 10);
        assertEquals(3, results.size(), "topN 超过文档数按文档数截取");
        for (int i = 0; i < results.size(); i++) {
            assertEquals(i, results.get(i).index());
            assertEquals(0.0f, results.get(i).score());
        }
        assertTrue(noop.rerank("查询", DOCS, 0).isEmpty(), "topN=0 返回空");
    }

    @Test
    void emptyCandidatesRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class, () -> new RoutingRerankService(List.of()));
    }
}
