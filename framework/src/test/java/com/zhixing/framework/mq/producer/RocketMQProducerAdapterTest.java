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

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * RocketMQProducerAdapter 契约断言（附录 A）：
 * sendInTransaction 发送失败或 sendStatus != SEND_OK 后，
 * executeLocalTransaction 返回 ROLLBACK 且本地事务回调未执行。
 * 适配器行为待 framework 轨道实现，先 @Disabled 避免红测。
 */
@Disabled("待 framework 轨道实现事务消息后启用")
class RocketMQProducerAdapterTest {

    @Test
    void failedSendShouldRollbackLocalTransactionWithoutInvokingCallback() {
        // 待适配器实现后补全断言：
        // 1. mock RocketMQTemplate#sendMessageInTransaction 抛 Throwable 的路径；
        // 2. mock 返回 sendStatus != SEND_OK 的路径；
        // 两种路径下 executeLocalTransaction 均返回 ROLLBACK，且本地事务回调未被调用。
    }
}
