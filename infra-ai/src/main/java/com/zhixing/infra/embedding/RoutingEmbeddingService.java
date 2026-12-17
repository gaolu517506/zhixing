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

import java.util.List;
import java.util.Objects;

import com.zhixing.framework.errorcode.BaseErrorCode;
import com.zhixing.framework.exception.RemoteException;

import lombok.extern.slf4j.Slf4j;

/**
 * 向量路由服务：ai.embedding.candidates 按优先级降级调用（priority 表序），
 * 成功结果经<b>代码断言</b>校验维度恒等于配置值（契约钉死 1536——
 * 断言失败即抛异常拒绝入库，杜绝错误维度向量污染向量库）。
 *
 * <p>无熔断语义（嵌入调用短平快、失败即降级）；全部候选不可用抛 RemoteException。</p>
 */
@Slf4j
public class RoutingEmbeddingService implements EmbeddingService {

    /**
     * 契约钉死的向量维度（config.md §5.5：dimension 引用 rag.default.dimension → 1536）。
     */
    public static final int CONTRACT_DIMENSION = 1536;

    private final List<EmbeddingClient> candidates;

    /**
     * 配置读取的向量维度（IA-5 装配从 ai.embedding.candidates[].dimension 注入）。
     */
    private final int configuredDimension;

    public RoutingEmbeddingService(List<EmbeddingClient> candidates, int configuredDimension) {
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalArgumentException("嵌入候选不能为空");
        }
        this.candidates = List.copyOf(candidates);
        this.configuredDimension = configuredDimension;
    }

    @Override
    public int dimension() {
        return configuredDimension;
    }

    @Override
    public float[] embed(String text) {
        return embedBatch(List.of(Objects.requireNonNull(text, "text"))).get(0);
    }

    @Override
    public List<float[]> embedBatch(List<String> texts) {
        RemoteException lastFailure = null;
        for (EmbeddingClient candidate : candidates) {
            try {
                List<float[]> vectors = candidate.embed(texts);
                assertDimension(candidate, vectors);
                return vectors;
            } catch (DimensionMismatchException e) {
                // 维度错配不降级：配置/模型错配换候选大概率同样错误，快速失败拒绝入库
                throw new RemoteException(e.getMessage(), BaseErrorCode.REMOTE_ERROR);
            } catch (RemoteException e) {
                lastFailure = e;
                log.warn("嵌入候选失败降级: {}/{} → {}", candidate.provider(), candidate.model(), e.getMessage());
            }
        }
        throw new RemoteException("全部嵌入候选不可用（最后失败: "
                + (lastFailure == null ? "unknown" : lastFailure.getMessage()) + "）", BaseErrorCode.REMOTE_ERROR);
    }

    /**
     * 维度钉死断言：返回向量维度必须恒等于配置维度（1536），不符即拒绝（不降级——
     * 维度错误是配置/模型错配，换候选大概率同样错误，快速失败优于静默污染）。
     */
    private void assertDimension(EmbeddingClient candidate, List<float[]> vectors) {
        for (float[] vector : vectors) {
            if (vector.length != configuredDimension) {
                throw new DimensionMismatchException(providerLabel(candidate) + " 返回维度 " + vector.length
                        + " 与配置维度 " + configuredDimension + " 不符（契约钉死 "
                        + CONTRACT_DIMENSION + "，拒绝入库）");
            }
        }
    }

    private static String providerLabel(EmbeddingClient candidate) {
        return candidate.provider() + "/" + candidate.model();
    }

    /**
     * 维度错配内部哨兵（非 RemoteException，避免被降级 catch 误吞）。
     */
    private static final class DimensionMismatchException extends RuntimeException {

        DimensionMismatchException(String message) {
            super(message);
        }
    }
}
