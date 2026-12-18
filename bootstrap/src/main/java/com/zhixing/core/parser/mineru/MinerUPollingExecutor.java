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

package com.zhixing.core.parser.mineru;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * MinerU 轮询执行器：按 pollIntervalSeconds 间隔查询批次状态直至终态或超时。
 */
@Component
public class MinerUPollingExecutor {

    private final MinerUClient client;
    private final MinerUProperties properties;

    public MinerUPollingExecutor(MinerUClient client, MinerUProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    /**
     * 阻塞轮询批次直到 DONE/FAILED/超时；返回最后一次任务状态快照。
     */
    public MinerUTaskState pollUntilTerminal(String batchId, String fileName) {
        long deadline = System.currentTimeMillis() + properties.getTimeoutSeconds() * 1000L;
        MinerUTaskState state = null;
        while (System.currentTimeMillis() < deadline) {
            state = client.queryBatch(batchId, fileName);
            if (state.getStatus() == MinerUStatus.DONE || state.getStatus() == MinerUStatus.FAILED) {
                return state;
            }
            try {
                Thread.sleep(properties.getPollIntervalSeconds() * 1000L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("MinerU 轮询被中断", ex);
            }
        }
        return MinerUTaskState.builder().batchId(batchId).fileName(fileName)
                .status(MinerUStatus.FAILED).errorMessage("轮询超时（" + properties.getTimeoutSeconds() + "s）").build();
    }

    /**
     * 等价便捷入口：提交 + 上传 + 轮询 + 下载，返回解包产物。
     */
    public MinerUResultUnpacker.Unpacked submitAndWait(String fileName, byte[] content) {
        BatchUploadTicket ticket = client.submitBatch(List.of(fileName));
        client.uploadFile(ticket.getUploadUrls().get(0), content);
        MinerUTaskState state = pollUntilTerminal(ticket.getBatchId(), fileName);
        if (state.getStatus() != MinerUStatus.DONE) {
            throw new IllegalStateException("MinerU 解析未完成: " + state.getErrorMessage());
        }
        return new MinerUResultUnpacker().unpack(client.downloadResult(state.getResultUrl()));
    }
}
