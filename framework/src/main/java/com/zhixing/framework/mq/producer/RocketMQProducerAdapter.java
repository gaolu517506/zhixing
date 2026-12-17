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

import java.util.UUID;
import java.util.function.Consumer;

import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.MessageConst;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.Message;
import org.springframework.messaging.support.MessageBuilder;

import com.zhixing.framework.mq.MessageWrapper;

import lombok.Lombok;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * RocketMQ 生产者实现：同步消息与事务消息统一以 {@link MessageWrapper} 为载荷，
 * keys 打到 {@link MessageConst#PROPERTY_KEYS} header；事务消息额外打 txId/topic header 供监听器委派。
 */
@Slf4j
@RequiredArgsConstructor
public class RocketMQProducerAdapter implements MessageQueueProducer {

    private final RocketMQTemplate rocketMQTemplate;

    private final DelegatingTransactionListener transactionListener;

    @Override
    public SendResult send(String topic, String keys, String bizDesc, Object body) {
        String effectiveKeys = blankToUuid(keys);
        Message<?> message = MessageBuilder
            .withPayload(MessageWrapper.builder().keys(effectiveKeys).body(body).build())
            .setHeader(MessageConst.PROPERTY_KEYS, effectiveKeys)
            .build();
        try {
            SendResult sendResult = rocketMQTemplate.syncSend(topic, message);
            log.info("同步消息发送成功：topic={} keys={} bizDesc={} sendStatus={} msgId={}",
                topic, effectiveKeys, bizDesc, sendResult.getSendStatus(), sendResult.getMsgId());
            return sendResult;
        } catch (Throwable t) {
            log.error("同步消息发送失败：topic={} keys={} bizDesc={}", topic, effectiveKeys, bizDesc, t);
            throw Lombok.sneakyThrow(t);
        }
    }

    @Override
    public void sendInTransaction(String topic, String keys, String bizDesc, Object body,
                                  Consumer<Object> localTransaction) {
        String effectiveKeys = blankToUuid(keys);
        String txId = UUID.randomUUID().toString();
        transactionListener.registerLocalTransaction(txId, localTransaction);
        Message<?> message = MessageBuilder
            .withPayload(MessageWrapper.builder().keys(effectiveKeys).body(body).build())
            .setHeader(MessageConst.PROPERTY_KEYS, effectiveKeys)
            .setHeader(DelegatingTransactionListener.HEADER_TX_ID, txId)
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, topic)
            .build();
        SendResult sendResult;
        try {
            sendResult = rocketMQTemplate.sendMessageInTransaction(topic, message, body);
        } catch (Throwable t) {
            transactionListener.unregisterLocalTransaction(txId);
            log.error("事务消息发送异常，已注销本地事务回调：topic={} keys={} bizDesc={} txId={}",
                topic, effectiveKeys, bizDesc, txId, t);
            throw Lombok.sneakyThrow(t);
        }
        if (sendResult == null || sendResult.getSendStatus() != SendStatus.SEND_OK) {
            transactionListener.unregisterLocalTransaction(txId);
            log.error("事务消息发送未成功，已注销本地事务回调：topic={} keys={} bizDesc={} txId={} sendStatus={}",
                topic, effectiveKeys, bizDesc, txId, sendResult == null ? "null" : sendResult.getSendStatus());
            return;
        }
        log.info("事务消息半消息发送成功：topic={} keys={} bizDesc={} txId={} msgId={}",
            topic, effectiveKeys, bizDesc, txId, sendResult.getMsgId());
    }

    private String blankToUuid(String keys) {
        return keys == null || keys.isEmpty() ? UUID.randomUUID().toString() : keys;
    }
}
