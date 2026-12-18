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

package com.zhixing.infra.model;

/**
 * 模型候选目标（不可变值对象）：全局候选池 ai.chat.candidates[] 的一项——
 * id 为候选标识（tier 候选表引用键），provider/model 定位到具体供应商客户端实例。
 */
public record ModelTarget(String id, String provider, String model) {

    public ModelTarget {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("候选 id 不能为空");
        }
    }
}
