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

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.client.producer.TransactionSendResult;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import com.zhixing.framework.mq.MessageWrapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * RocketMQProducerAdapter 契约断言（附录 A）：
 * sendInTransaction 发送失败或 sendStatus != SEND_OK 后，
 * executeLocalTransaction 返回 ROLLBACK 且本地事务回调未执行。
 * 另附 COMMIT 对照、checkLocalTransaction 三态委派断言，
 * 及 §8.4 v1.0.2 回查载荷双路径断言（MessageWrapper 对象直用 / JSON 字节反序列化，损坏载荷落 UNKNOWN）。
 */
class RocketMQProducerAdapterTest {

    @Test
    void failedSendShouldRollbackLocalTransactionWithoutInvokingCallback() {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        when(template.sendMessageInTransaction(anyString(), any(), any()))
            .thenThrow(new MessagingException("broker unavailable"));
        AtomicReference<String> unregisteredTxId = new AtomicReference<>();
        DelegatingTransactionListener spyListener = spyListenerCapturingUnregister(unregisteredTxId);
        RocketMQProducerAdapter adapter = new RocketMQProducerAdapter(template, spyListener);

        AtomicInteger callbackInvocations = new AtomicInteger();
        assertThatThrownBy(() -> adapter.sendInTransaction("order-topic", "order-1", "下单",
                "body", callbackOf(callbackInvocations)))
            .isInstanceOf(MessagingException.class);

        // 发送抛异常 → 本地事务回调已注销：同 txId 的 executeLocalTransaction 返回 ROLLBACK，且回调从未执行
        assertThat(unregisteredTxId.get()).isNotBlank();
        assertThat(callbackInvocations.get()).isZero();
        assertThat(spyListener.executeLocalTransaction(txMessage(unregisteredTxId.get()), "body"))
            .isEqualTo(RocketMQLocalTransactionState.ROLLBACK);
        assertThat(callbackInvocations.get()).isZero();
    }

    @Test
    void nonOkSendStatusShouldRollbackLocalTransactionWithoutInvokingCallback() {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        TransactionSendResult sendResult = new TransactionSendResult();
        sendResult.setSendStatus(SendStatus.FLUSH_DISK_TIMEOUT);
        when(template.sendMessageInTransaction(anyString(), any(), any())).thenReturn(sendResult);
        AtomicReference<String> unregisteredTxId = new AtomicReference<>();
        DelegatingTransactionListener spyListener = spyListenerCapturingUnregister(unregisteredTxId);
        RocketMQProducerAdapter adapter = new RocketMQProducerAdapter(template, spyListener);

        AtomicInteger callbackInvocations = new AtomicInteger();
        adapter.sendInTransaction("order-topic", "order-2", "下单",
            "body", callbackOf(callbackInvocations));

        // sendStatus != SEND_OK → 本地事务回调已注销：同 txId 的 executeLocalTransaction 返回 ROLLBACK，且回调从未执行
        assertThat(unregisteredTxId.get()).isNotBlank();
        assertThat(callbackInvocations.get()).isZero();
        assertThat(spyListener.executeLocalTransaction(txMessage(unregisteredTxId.get()), "body"))
            .isEqualTo(RocketMQLocalTransactionState.ROLLBACK);
        assertThat(callbackInvocations.get()).isZero();
    }

    @Test
    void successfulSendShouldCommitLocalTransactionWithCallbackInvoked() {
        RocketMQTemplate template = mock(RocketMQTemplate.class);
        TransactionSendResult sendResult = new TransactionSendResult();
        sendResult.setSendStatus(SendStatus.SEND_OK);
        sendResult.setMsgId("msg-1");
        when(template.sendMessageInTransaction(anyString(), any(), any())).thenReturn(sendResult);
        DelegatingTransactionListener spyListener = spy(new DelegatingTransactionListener());
        AtomicReference<String> registeredTxId = new AtomicReference<>();
        doAnswer(invocation -> {
            registeredTxId.set(invocation.getArgument(0));
            invocation.callRealMethod();
            return null;
        }).when(spyListener).registerLocalTransaction(anyString(), any());
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        TransactionStatus transactionStatus = mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class))).thenReturn(transactionStatus);
        ReflectionTestUtils.setField(spyListener, "transactionManager", transactionManager);
        RocketMQProducerAdapter adapter = new RocketMQProducerAdapter(template, spyListener);

        AtomicReference<Object> receivedArg = new AtomicReference<>();
        adapter.sendInTransaction("order-topic", "order-3", "下单",
            "body", receivedArg::set);

        // SEND_OK → 回调保留：executeLocalTransaction 经 TransactionTemplate 执行回调后 COMMIT
        verify(spyListener, never()).unregisterLocalTransaction(anyString());
        assertThat(spyListener.executeLocalTransaction(txMessage(registeredTxId.get()), "body"))
            .isEqualTo(RocketMQLocalTransactionState.COMMIT);
        assertThat(receivedArg.get()).isEqualTo("body");
        verify(transactionManager).commit(transactionStatus);
    }

    @Test
    void checkLocalTransactionShouldDelegateToRegisteredChecker() {
        DelegatingTransactionListener listener = new DelegatingTransactionListener();

        // 缺失 checker → ROLLBACK
        assertThat(listener.checkLocalTransaction(checkMessage("unknown-topic")))
            .isEqualTo(RocketMQLocalTransactionState.ROLLBACK);

        listener.registerChecker("commit-topic", message -> true);
        assertThat(listener.checkLocalTransaction(checkMessage("commit-topic")))
            .isEqualTo(RocketMQLocalTransactionState.COMMIT);

        listener.registerChecker("rollback-topic", message -> false);
        assertThat(listener.checkLocalTransaction(checkMessage("rollback-topic")))
            .isEqualTo(RocketMQLocalTransactionState.ROLLBACK);

        listener.registerChecker("error-topic", message -> {
            throw new IllegalStateException("db down");
        });
        assertThat(listener.checkLocalTransaction(checkMessage("error-topic")))
            .isEqualTo(RocketMQLocalTransactionState.UNKNOWN);
    }

    /** 契约 §8.4 v1.0.2：真实回查链路 payload 为 JSON 字节（byte[]）——经反序列化解析为 MessageWrapper 后委派 checker。 */
    @Test
    void checkLocalTransactionShouldResolveJsonBytesPayload() {
        DelegatingTransactionListener listener = new DelegatingTransactionListener();
        AtomicReference<Object> seen = new AtomicReference<>();
        listener.registerChecker("bytes-topic", wrapper -> {
            seen.set(wrapper);
            return true;
        });

        byte[] json = "{\"keys\":\"order-9\",\"body\":{\"docId\":\"d-1\"}}"
            .getBytes(StandardCharsets.UTF_8);
        Message<?> brokerMessage = MessageBuilder
            .withPayload(json)
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, "bytes-topic")
            .build();

        assertThat(listener.checkLocalTransaction(brokerMessage))
            .isEqualTo(RocketMQLocalTransactionState.COMMIT);
        MessageWrapper<?> resolved = (MessageWrapper<?>) seen.get();
        assertThat(resolved.getKeys()).isEqualTo("order-9");
        // 回查链路 body 为 JSON 泛型对象（Map），非原业务类型——checker 须按此消费
        assertThat(resolved.getBody()).isInstanceOf(Map.class);
        assertThat((Map<Object, Object>) resolved.getBody()).containsEntry("docId", "d-1");
    }

    /** 契约 §8.4 v1.0.2：载荷不可解析（损坏 JSON）→ UNKNOWN（broker 再次回查），不误判 COMMIT/ROLLBACK。 */
    @Test
    void checkLocalTransactionShouldFallbackToUnknownOnUnresolvablePayload() {
        DelegatingTransactionListener listener = new DelegatingTransactionListener();
        AtomicInteger checkerInvocations = new AtomicInteger();
        listener.registerChecker("corrupt-topic", wrapper -> {
            checkerInvocations.incrementAndGet();
            return true;
        });

        Message<?> corrupt = MessageBuilder
            .withPayload("not-json".getBytes(StandardCharsets.UTF_8))
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, "corrupt-topic")
            .build();

        assertThat(listener.checkLocalTransaction(corrupt))
            .isEqualTo(RocketMQLocalTransactionState.UNKNOWN);
        assertThat(checkerInvocations.get()).isZero();

        Message<?> unsupported = MessageBuilder
            .withPayload(42)
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, "corrupt-topic")
            .build();
        assertThat(listener.checkLocalTransaction(unsupported))
            .isEqualTo(RocketMQLocalTransactionState.UNKNOWN);
    }

    private DelegatingTransactionListener spyListenerCapturingUnregister(AtomicReference<String> unregisteredTxId) {
        DelegatingTransactionListener spyListener = spy(new DelegatingTransactionListener());
        doAnswer(invocation -> {
            unregisteredTxId.set(invocation.getArgument(0));
            invocation.callRealMethod();
            return null;
        }).when(spyListener).unregisterLocalTransaction(anyString());
        return spyListener;
    }

    private Consumer<Object> callbackOf(AtomicInteger callbackInvocations) {
        return arg -> callbackInvocations.incrementAndGet();
    }

    private Message<?> txMessage(String txId) {
        return MessageBuilder
            .withPayload(MessageWrapper.builder().keys("order-1").body("body").build())
            .setHeader(DelegatingTransactionListener.HEADER_TX_ID, txId)
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, "order-topic")
            .build();
    }

    private Message<?> checkMessage(String topic) {
        return MessageBuilder
            .withPayload(MessageWrapper.builder().keys("order-1").body("body").build())
            .setHeader(DelegatingTransactionListener.HEADER_TOPIC, topic)
            .build();
    }
}
