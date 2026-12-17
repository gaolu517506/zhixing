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
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.function.Consumer;

import org.apache.rocketmq.spring.annotation.RocketMQTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionListener;
import org.apache.rocketmq.spring.core.RocketMQLocalTransactionState;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.messaging.Message;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.google.gson.Gson;
import com.zhixing.framework.mq.MessageWrapper;

import lombok.extern.slf4j.Slf4j;

/**
 * 通用事务消息监听器：本地事务回调按 txId 委派（per-message，仅当前实例），
 * 回查按 topic 委派给业务方 TransactionChecker（per-topic）。
 * 三态结论：缺失回调/checker 或本地事务异常 → ROLLBACK；执行成功 → COMMIT；回查解析异常 → UNKNOWN。
 */
@Slf4j
@RocketMQTransactionListener
public class DelegatingTransactionListener implements RocketMQLocalTransactionListener {

    private static final Gson GSON = new Gson();

    static final String HEADER_TX_ID = "TRANSACTION_CONTEXT_ID";

    static final String HEADER_TOPIC = "TRANSACTION_TOPIC";

    private final ConcurrentMap<String, Consumer<Object>> localTransactionMap = new ConcurrentHashMap<>();

    private final ConcurrentMap<String, TransactionChecker> checkerMap = new ConcurrentHashMap<>();

    @Autowired
    private PlatformTransactionManager transactionManager;

    public void registerLocalTransaction(String txId, Consumer<Object> localTransaction) {
        localTransactionMap.put(txId, localTransaction);
    }

    void unregisterLocalTransaction(String txId) {
        localTransactionMap.remove(txId);
    }

    public void registerChecker(String topic, TransactionChecker checker) {
        checkerMap.put(topic, checker);
    }

    @Override
    public RocketMQLocalTransactionState executeLocalTransaction(Message message, Object arg) {
        String txId = (String) message.getHeaders().get(HEADER_TX_ID);
        Consumer<Object> localTransaction = txId == null ? null : localTransactionMap.remove(txId);
        if (localTransaction == null) {
            log.warn("本地事务回调缺失，消息回滚：txId={}", txId);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> localTransaction.accept(arg));
            return RocketMQLocalTransactionState.COMMIT;
        } catch (Exception e) {
            log.error("本地事务执行异常，消息回滚：txId={}", txId, e);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
    }

    @Override
    public RocketMQLocalTransactionState checkLocalTransaction(Message message) {
        String topic = (String) message.getHeaders().get(HEADER_TOPIC);
        TransactionChecker checker = topic == null ? null : checkerMap.get(topic);
        if (checker == null) {
            log.warn("topic 回查 checker 缺失，消息回滚：topic={}", topic);
            return RocketMQLocalTransactionState.ROLLBACK;
        }
        try {
            MessageWrapper<?> wrapper = resolveWrapper(message.getPayload());
            boolean committed = checker.check(wrapper);
            log.info("事务回查完成：topic={} committed={}", topic, committed);
            return committed ? RocketMQLocalTransactionState.COMMIT : RocketMQLocalTransactionState.ROLLBACK;
        } catch (Exception e) {
            log.error("事务回查异常，返回未知状态待再次回查：topic={}", topic, e);
            return RocketMQLocalTransactionState.UNKNOWN;
        }
    }

    /**
     * 回查载荷解析（契约 §8.4 v1.0.2 修订，有意偏差第 5 处）：真实回查链路（broker 回查）经
     * rocketmq-spring {@code convertToSpringMessage} 还原的 payload 为消息体 JSON 字节，直接强转
     * MessageWrapper 必然 ClassCastException；进程内/单测路径 payload 保持 MessageWrapper 对象。
     * 两类载荷分别解析，反序列化失败交由外层 catch 落 UNKNOWN（broker 再次回查）。
     * 回查链路 body 为 JSON 泛型对象（Map/JsonObject），checker 实现须按此消费（契约 §8.3 备注）。
     */
    private MessageWrapper<?> resolveWrapper(Object payload) {
        if (payload instanceof MessageWrapper<?> wrapper) {
            return wrapper;
        }
        if (payload instanceof byte[] bytes) {
            return GSON.fromJson(new String(bytes, StandardCharsets.UTF_8), MessageWrapper.class);
        }
        throw new IllegalStateException("不可识别的回查载荷类型：" + payload.getClass());
    }
}
