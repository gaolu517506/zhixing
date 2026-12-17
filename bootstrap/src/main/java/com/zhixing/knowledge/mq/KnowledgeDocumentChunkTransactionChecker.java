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

package com.zhixing.knowledge.mq;

import com.zhixing.framework.mq.MessageWrapper;
import com.zhixing.framework.mq.producer.TransactionChecker;
import com.zhixing.knowledge.dao.entity.KnowledgeDocumentDO;
import com.zhixing.knowledge.dao.mapper.KnowledgeDocumentMapper;
import com.zhixing.knowledge.mq.event.KnowledgeDocumentChunkEvent;

import cn.hutool.json.JSONUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Component;

/**
 * 分块事务回查器：按消息 keys（docId）查 DB 文档行是否已提交（消息内容驱动，
 * 不依赖内存态——framework-api v1.0.2 语义）；文档行存在即本地事务已提交。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KnowledgeDocumentChunkTransactionChecker implements TransactionChecker {

    private final KnowledgeDocumentMapper documentMapper;

    @Override
    public boolean check(MessageWrapper<?> message) {
        // v1.0.2：真实回查链路 body 为 JSON 泛型对象，按 keys 查 DB，不强转 body 类型
        String docId = message.getKeys();
        if (docId == null && message.getBody() != null) {
            try {
                docId = JSONUtil.parseObj(JSONUtil.toJsonStr(message.getBody()))
                        .getByPath("body.docId", String.class);
            } catch (Exception ignored) {
                // 解析失败按回滚处理
            }
        }
        if (docId == null) {
            log.warn("事务回查缺少 docId keys，按回滚处理");
            return false;
        }
        KnowledgeDocumentDO document = documentMapper.selectById(docId);
        boolean committed = document != null;
        log.info("事务回查 docId={} → {}", docId, committed ? "COMMIT（文档行已提交）" : "ROLLBACK（行缺失）");
        return committed;
    }
}
