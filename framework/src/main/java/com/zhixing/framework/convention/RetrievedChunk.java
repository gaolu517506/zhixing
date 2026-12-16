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

package com.zhixing.framework.convention;

import java.util.Comparator;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * RAG 检索命中结果：各取数与通道出口共用的唯一排序基准，
 * {@link #BY_SCORE_DESC} 为公开冻结常量，下游截断与 RRF 以该名次为基准。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder(toBuilder = true)
public class RetrievedChunk {

    /**
     * 相关性降序；null/非有限值（NaN、±Infinity）沉底。
     */
    public static final Comparator<RetrievedChunk> BY_SCORE_DESC =
            (a, b) -> Float.compare(sortScore(b), sortScore(a));

    /**
     * 命中记录唯一标识（向量库 primary key 或文档 id）。
     */
    private String id;

    /**
     * 命中文本内容。
     */
    private String text;

    /**
     * 命中得分，越大越相关。
     */
    private Float score;

    /**
     * 所属知识库 collection（无库来源为 null）。
     */
    private String collectionName;

    /**
     * 所属文档 ID（元数据富化补齐，未富化为 null）。
     */
    private String docId;

    /**
     * 分块在文档中的序号，从 0 开始（富化补齐）。
     */
    private Integer chunkIndex;

    /**
     * 所属文档名称（富化补齐）。
     */
    private String docName;

    private static float sortScore(RetrievedChunk chunk) {
        Float score = chunk.getScore();
        return score == null || !Float.isFinite(score) ? Float.NEGATIVE_INFINITY : score;
    }
}
