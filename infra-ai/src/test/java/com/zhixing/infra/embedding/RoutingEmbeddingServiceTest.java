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

package com.zhixing.infra.embedding;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.zhixing.framework.exception.RemoteException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 向量路由服务断言（IA-4 票面点名：维度钉死断言）：维度恒 1536 配置断言、
 * 错配维度拒绝不降级、候选失败降级顺序、全败抛异常。
 */
class RoutingEmbeddingServiceTest {

    private static final int DIM = 1536;

    /**
     * 打桩客户端：可控返回维度/失败。
     */
    private static EmbeddingClient stub(String id, int dimension, RemoteException failure,
            List<String> callLog) {
        return new EmbeddingClient() {
            @Override
            public String provider() {
                return id;
            }

            @Override
            public String model() {
                return "model-" + id;
            }

            @Override
            public int dimension() {
                return dimension;
            }

            @Override
            public List<float[]> embed(List<String> texts) {
                if (callLog != null) {
                    callLog.add(id);
                }
                if (failure != null) {
                    throw failure;
                }
                List<float[]> vectors = new ArrayList<>();
                for (String ignored : texts) {
                    vectors.add(new float[dimension]);
                }
                return vectors;
            }
        };
    }

    @Test
    void dimensionShouldComeFromConfiguration() {
        RoutingEmbeddingService service = new RoutingEmbeddingService(
                List.of(stub("siliconflow", DIM, null, null)), DIM);
        assertEquals(DIM, service.dimension());
        assertEquals(1536, RoutingEmbeddingService.CONTRACT_DIMENSION, "契约钉死常量");
    }

    @Test
    void contractDimensionIs1536() {
        assertEquals(1536, RoutingEmbeddingService.CONTRACT_DIMENSION);
    }

    @Test
    void successfulCandidateReturnsDimensionCompliantVectors() {
        RoutingEmbeddingService service = new RoutingEmbeddingService(
                List.of(stub("siliconflow", DIM, null, null)), DIM);
        List<float[]> vectors = service.embedBatch(List.of("你好", "世界"));
        assertEquals(2, vectors.size());
        assertEquals(DIM, vectors.get(0).length);
        assertEquals(DIM, vectors.get(1).length);
    }

    @Test
    void dimensionMismatchIsRejectedWithoutFailover() {
        List<String> calls = new ArrayList<>();
        // 首候选返回 1024 维错配向量；错配必须快速失败而非降级到次选
        EmbeddingClient wrong = stub("siliconflow", 1024, null, calls);
        EmbeddingClient backup = stub("bailian", DIM, null, calls);
        RoutingEmbeddingService service = new RoutingEmbeddingService(List.of(wrong, backup), DIM);

        RemoteException error = assertThrows(RemoteException.class,
                () -> service.embedBatch(List.of("文本")));
        assertTrue(error.getMessage().contains("1024"));
        assertTrue(error.getMessage().contains("1536"));
        assertEquals(List.of("siliconflow"), calls, "维度错配不降级（换候选大概率同样错配）");
    }

    @Test
    void failingCandidateFailoversToNextInPriorityOrder() {
        List<String> calls = new ArrayList<>();
        EmbeddingClient broken = stub("siliconflow", DIM,
                new RemoteException("siliconflow 不可用"), calls);
        EmbeddingClient healthy = stub("bailian", DIM, null, calls);
        RoutingEmbeddingService service = new RoutingEmbeddingService(List.of(broken, healthy), DIM);

        List<float[]> vectors = service.embedBatch(List.of("降级成功"));
        assertEquals(List.of("siliconflow", "bailian"), calls, "按 priority 表序降级");
        assertEquals(DIM, vectors.get(0).length);
    }

    @Test
    void allCandidatesExhaustedThrowsRemoteException() {
        EmbeddingClient broken1 = stub("siliconflow", DIM, new RemoteException("失败1"), null);
        EmbeddingClient broken2 = stub("bailian", DIM, new RemoteException("失败2"), null);
        RoutingEmbeddingService service = new RoutingEmbeddingService(List.of(broken1, broken2), DIM);

        RemoteException error = assertThrows(RemoteException.class,
                () -> service.embedBatch(List.of("文本")));
        assertTrue(error.getMessage().contains("全部嵌入候选不可用"));
    }

    @Test
    void emptyCandidatesRejectedAtConstruction() {
        assertThrows(IllegalArgumentException.class,
                () -> new RoutingEmbeddingService(List.of(), DIM));
    }
}
