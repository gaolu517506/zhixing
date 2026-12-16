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

package com.zhixing.framework.mq.producer;

import java.util.function.Consumer;

import org.apache.rocketmq.client.producer.SendResult;

/**
 * 消息队列生产者接口。
 */
public interface MessageQueueProducer {

    /**
     * 同步发送；keys 为空时以 UUID 兜底；返回 RocketMQ SendResult（msgId、sendStatus 等）。
     */
    SendResult send(String topic, String keys, String bizDesc, Object body);

    /**
     * 事务消息：half 消息 → 本地事务（抛异常则 ROLLBACK）→ commit/rollback；
     * 回查依赖按 topic 注册的 TransactionChecker（需提前 DelegatingTransactionListener#registerChecker 注册）。
     */
    void sendInTransaction(String topic, String keys, String bizDesc, Object body,
                           Consumer<Object> localTransaction);
}
