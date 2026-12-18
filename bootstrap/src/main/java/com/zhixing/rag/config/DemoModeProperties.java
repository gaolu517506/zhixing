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

package com.zhixing.rag.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Data;

/**
 * 体验环境（demo）模式开关：绑定 `zhixing.demo-mode`，默认 false。
 */
@Data
@ConfigurationProperties(prefix = "zhixing")
public class DemoModeProperties {

    /**
     * 体验环境只读开关：开启后写操作被拒绝、SSE 问答走 reject 流（endpoints §0.7）。
     */
    private boolean demoMode = false;
}
