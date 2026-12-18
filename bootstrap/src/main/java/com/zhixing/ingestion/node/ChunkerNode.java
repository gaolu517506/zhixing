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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.zhixing.core.chunk.model.ChunkDraft;
import com.zhixing.core.chunk.model.ChunkMetadata;
import com.zhixing.core.chunk.text.TextSplitter;
import com.zhixing.ingestion.domain.context.IngestionContext;
import com.zhixing.ingestion.domain.enums.IngestionNodeType;
import com.zhixing.ingestion.domain.pipeline.NodeConfig;
import com.zhixing.ingestion.domain.settings.ChunkerSettings;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Component;

/**
 * Chunker 节点：按 ChunkerSettings（附录 D：strategy=fixed_size + chunkSize + overlapSize）
 * 对有效文本固定窗口切分，产出 ChunkDraft 进上下文（chunkIndex 从 0 连续编号）。
 */
@Component
@RequiredArgsConstructor
public class ChunkerNode extends IngestionNode {

    private final TextSplitter textSplitter;

    @Override
    public IngestionNodeType nodeType() {
        return IngestionNodeType.CHUNKER;
    }

    @Override
    protected Map<String, Object> doExecute(NodeConfig config, IngestionContext context) {
        ChunkerSettings settings = bindSettings(config);
        String text = context.getDocument().effectiveText();
        if (text == null || text.isBlank()) {
            throw new IllegalStateException("Chunker 节点缺少输入文本");
        }
        int chunkSize = settings.getChunkSize() == null ? 512 : settings.getChunkSize();
        int overlapSize = settings.getOverlapSize() == null ? 0 : settings.getOverlapSize();
        String strategy = settings.getStrategy() == null ? "fixed_size" : settings.getStrategy();
        if (!"fixed_size".equalsIgnoreCase(strategy)) {
            throw new IllegalStateException("不支持的分块策略: " + strategy);
        }
        List<String> pieces = textSplitter.split(text, chunkSize, overlapSize);
        List<ChunkDraft> drafts = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            drafts.add(ChunkDraft.builder()
                    .content(pieces.get(i))
                    .metadata(ChunkMetadata.builder()
                            .docId(context.getTaskId())
                            .docName(context.getDocument().getFileName())
                            .chunkIndex(i)
                            .build())
                    .build());
        }
        context.setChunks(drafts);
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("chunkCount", drafts.size());
        output.put("strategy", strategy);
        output.put("chunkSize", chunkSize);
        output.put("overlapSize", overlapSize);
        return output;
    }

    private ChunkerSettings bindSettings(NodeConfig config) {
        Map<String, Object> settings = config.getSettings();
        if (settings == null || settings.isEmpty()) {
            return ChunkerSettings.builder().build();
        }
        return JSONUtil.toBean(JSONUtil.toJsonStr(settings), ChunkerSettings.class);
    }
}
