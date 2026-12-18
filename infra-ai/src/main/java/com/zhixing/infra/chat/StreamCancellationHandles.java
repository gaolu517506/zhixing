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

package com.zhixing.infra.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * {@link StreamCancellationHandle} 工厂。
 *
 * <p>两种构造形态：{@link #create()} 独立句柄（LLMService 层向调用方下发的基本形态）；
 * {@link #composites(StreamCancellationHandle...)} 聚合句柄——路由层持有聚合句柄作为总开关，
 * 降级切换时单独 {@code cancel()} 旧候选子句柄不影响总开关，总开关取消则联动取消全部子句柄。</p>
 */
public final class StreamCancellationHandles {

    private StreamCancellationHandles() {
    }

    /**
     * 创建独立取消句柄。
     */
    public static StreamCancellationHandle create() {
        return new DefaultHandle();
    }

    /**
     * 创建聚合句柄：总开关取消时联动取消全部子句柄；子句柄各自取消不反向传播。
     *
     * @param handles 子句柄，可变长（可为空）
     * @return 聚合句柄
     */
    public static StreamCancellationHandle composites(StreamCancellationHandle... handles) {
        return new CompositeHandle(List.of(handles));
    }

    /**
     * 基本实现：CAS 幂等取消 + 取消动作列表（并发注册安全，动作异常互不波及）。
     */
    private static final class DefaultHandle implements StreamCancellationHandle {

        private final AtomicBoolean cancelled = new AtomicBoolean(false);

        private final List<Runnable> actions = new CopyOnWriteArrayList<>();

        @Override
        public boolean isCancelled() {
            return cancelled.get();
        }

        @Override
        public boolean cancel() {
            if (!cancelled.compareAndSet(false, true)) {
                return false;
            }
            for (Runnable action : actions) {
                runSafely(action);
            }
            return true;
        }

        @Override
        public void onCancel(Runnable action) {
            actions.add(action);
            if (cancelled.get()) {
                // 已取消后注册：立即补执行，保证挂接动作不丢
                runSafely(action);
            }
        }

        private void runSafely(Runnable action) {
            try {
                action.run();
            } catch (RuntimeException e) {
                // 单个取消动作异常不阻断其余动作，也不向取消发起方传播
            }
        }
    }

    /**
     * 聚合实现：总开关取消 → 逐个子句柄取消；自身取消动作经 DefaultHandle 承载。
     */
    private static final class CompositeHandle implements StreamCancellationHandle {

        private final DefaultHandle self = new DefaultHandle();

        private final List<StreamCancellationHandle> children;

        private CompositeHandle(List<StreamCancellationHandle> children) {
            this.children = new ArrayList<>(children);
        }

        @Override
        public boolean isCancelled() {
            return self.isCancelled();
        }

        @Override
        public boolean cancel() {
            boolean effective = self.cancel();
            if (effective) {
                for (StreamCancellationHandle child : children) {
                    child.cancel();
                }
            }
            return effective;
        }

        @Override
        public void onCancel(Runnable action) {
            self.onCancel(action);
        }
    }
}
