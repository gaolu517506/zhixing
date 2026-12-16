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

package com.zhixing.framework.trace;

/**
 * 跨线程 stream 节点 Trace 支持。
 */
public interface RagStreamTraceSupport {

    /**
     * 调用线程开 stream 节点：插入 RUNNING 行 + nodeId 压入当前线程 NODE_STACK；
     * 调用线程同步部分结束前须调用 detach() 弹栈，finish 由异步线程触发。
     */
    StreamSpan beginStreamNode(String name, String type);

    interface StreamSpan {

        /**
         * 弹出 nodeId，不 finish。
         */
        void detach();

        /**
         * 异步线程 onComplete，CAS 幂等。
         */
        void finishSuccess();

        /**
         * 异步线程 onError，CAS 幂等。
         */
        void finishError(Throwable error);

        /**
         * cancel 路径：未 finish 则按取消语义收尾。
         */
        void finishCancelledIfRunning();
    }

    /**
     * 关闭 trace 时的全 no-op 空实现常量。
     */
    StreamSpan NOOP_SPAN = new StreamSpan() {
        @Override
        public void detach() {
        }

        @Override
        public void finishSuccess() {
        }

        @Override
        public void finishError(Throwable error) {
        }

        @Override
        public void finishCancelledIfRunning() {
        }
    };
}
