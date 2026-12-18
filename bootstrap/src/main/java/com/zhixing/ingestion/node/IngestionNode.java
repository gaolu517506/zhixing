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

package com.zhixing.ingestion.node;

import java.util.Map;

import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.result.NodeResult;

/**
 * 摄取节点基类（模板方法）：execute 统一计时/异常捕获/结果封装，
 * 子类实现 doExecute 返回节点输出表；nodeType 声明节点类型（引擎按类型分发）。
 */
public abstract class IngestionNode {

    /**
     * 执行节点（模板方法）：计时 + doExecute + 异常转失败结果（不向外抛）。
     */
    public final NodeResult execute(NodeConfig config, IngestionContext context) {
        long start = System.currentTimeMillis();
        try {
            Map<String, Object> output = doExecute(config, context);
            long elapsed = System.currentTimeMillis() - start;
            return NodeResult.success(elapsed, summary(output), output);
        } catch (Exception ex) {
            long elapsed = System.currentTimeMillis() - start;
            String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            return NodeResult.failed(elapsed, message);
        }
    }

    /**
     * 节点核心逻辑：返回输出表（可为空 Map）。
     */
    protected abstract Map<String, Object> doExecute(NodeConfig config, IngestionContext context);

    /**
     * 节点类型（引擎按此分发）。
     */
    public abstract IngestionNodeType nodeType();

    /**
     * 成功摘要（输出表默认摘要，子类可覆写）。
     */
    protected String summary(Map<String, Object> output) {
        return output == null || output.isEmpty() ? "完成" : output.toString();
    }
}
