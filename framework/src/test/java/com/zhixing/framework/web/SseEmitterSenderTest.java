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

import java.io.IOException;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * SseEmitterSender 关闭语义断言（framework-api.md §10.3）：
 * 构造注册三回调置 closed；sendEvent 静默守卫与异常收尾；
 * complete/fail CAS 幂等，连接只关一次。
 */
@SuppressWarnings("unchecked")
class SseEmitterSenderTest {

    private final SseEmitter emitter = mock(SseEmitter.class);

    @Test
    void constructorShouldRegisterThreeCloseCallbacks() {
        new SseEmitterSender(emitter);

        verify(emitter).onCompletion(any(Runnable.class));
        verify(emitter).onTimeout(any(Runnable.class));
        verify(emitter).onError(any(Consumer.class));
    }

    @Test
    void sendEventWithoutNameShouldSendDataDirectly() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);

        sender.sendEvent(null, "payload");

        verify(emitter).send("payload");
    }

    @Test
    void sendEventWithNameShouldSendNamedEvent() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);

        sender.sendEvent("answer", "payload");

        verify(emitter).send(any(SseEmitter.SseEventBuilder.class));
    }

    @Test
    void sendEventShouldEnterFailWhenSendThrows() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);
        IOException brokenPipe = new IOException("broken pipe");
        doThrow(brokenPipe).when(emitter).send("payload");

        assertThatCode(() -> sender.sendEvent(null, "payload")).doesNotThrowAnyException();

        verify(emitter).completeWithError(brokenPipe);
    }

    @Test
    void sendEventShouldSilentlySkipWhenClosed() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);
        sender.complete();

        sender.sendEvent("answer", "payload");

        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter, never()).send(any(Object.class));
    }

    @Test
    void completeShouldCloseEmitterOnlyOnce() {
        SseEmitterSender sender = new SseEmitterSender(emitter);

        sender.complete();
        sender.complete();

        verify(emitter, times(1)).complete();
    }

    @Test
    void failShouldCompleteWithErrorOnlyOnce() {
        SseEmitterSender sender = new SseEmitterSender(emitter);
        RuntimeException boom = new RuntimeException("boom");

        sender.fail(boom);
        sender.fail(boom);

        verify(emitter, times(1)).completeWithError(boom);
    }

    @Test
    void completionCallbackShouldMarkClosed() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);
        ArgumentCaptor<Runnable> completionCallback = ArgumentCaptor.forClass(Runnable.class);
        verify(emitter).onCompletion(completionCallback.capture());

        completionCallback.getValue().run();

        sender.sendEvent("answer", "payload");
        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter, never()).send(any(Object.class));
    }

    @Test
    void errorCallbackShouldMarkClosed() throws IOException {
        SseEmitterSender sender = new SseEmitterSender(emitter);
        ArgumentCaptor<Consumer<Throwable>> errorCallback = ArgumentCaptor.forClass(Consumer.class);
        verify(emitter).onError(errorCallback.capture());

        errorCallback.getValue().accept(new IOException("io error"));

        sender.sendEvent("answer", "payload");
        verify(emitter, never()).send(any(SseEmitter.SseEventBuilder.class));
        verify(emitter, never()).send(any(Object.class));
    }
}
