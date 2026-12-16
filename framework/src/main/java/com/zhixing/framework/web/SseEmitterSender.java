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

package com.zhixing.framework.web;

import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import lombok.extern.slf4j.Slf4j;

/**
 * SSE 发送器封装（签名层骨架，行为实现待 framework 轨道补全）：
 * 线程安全封装，内部 AtomicBoolean 保证连接只关闭一次。
 */
@Slf4j
public class SseEmitterSender {

    private final SseEmitter emitter;

    private final AtomicBoolean closed = new AtomicBoolean(false);

    public SseEmitterSender(SseEmitter emitter) {
        this.emitter = emitter;
    }

    public void sendEvent(String eventName, Object data) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }

    public void complete() {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }

    public void fail(Throwable throwable) {
        throw new UnsupportedOperationException("待 framework 轨道实现");
    }
}
