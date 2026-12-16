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

import com.zhixing.framework.mq.MessageWrapper;

/**
 * 事务回查接口。
 */
public interface TransactionChecker {

    /**
     * true = 本地事务已提交（消息投递），false = 已回滚（消息丢弃）；
     * 实现必须基于消息内容查 DB，不可依赖内存态。
     */
    boolean check(MessageWrapper<?> message);
}
