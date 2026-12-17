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

package com.zhixing.infra.enums;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 模型枚举断言：四供应商/三档位配置键解析（大小写不敏感、未知值 fail-fast）。
 */
class ModelEnumsTest {

    @Test
    void modelProviderShouldResolveFourConfiguredKeys() {
        assertEquals(ModelProvider.BAILIAN, ModelProvider.fromConfigKey("bailian"));
        assertEquals(ModelProvider.SILICONFLOW, ModelProvider.fromConfigKey("SiliconFlow"));
        assertEquals(ModelProvider.DEEPSEEK, ModelProvider.fromConfigKey("DEEPSEEK"));
        assertEquals(ModelProvider.ZHIPU, ModelProvider.fromConfigKey("zhipu"));
        assertThrows(IllegalArgumentException.class, () -> ModelProvider.fromConfigKey("no-such"));
    }

    @Test
    void modelProviderConfigKeysShouldBeLowercase() {
        for (ModelProvider provider : ModelProvider.values()) {
            assertEquals(provider.name().toLowerCase(), provider.configKey());
        }
    }

    @Test
    void tierShouldResolveThreeConfigKeys() {
        assertEquals(Tier.FAST, Tier.fromConfigKey("fast"));
        assertEquals(Tier.STANDARD, Tier.fromConfigKey("Standard"));
        assertEquals(Tier.DEEP, Tier.fromConfigKey("DEEP"));
        assertThrows(IllegalArgumentException.class, () -> Tier.fromConfigKey("turbo"));
    }

    @Test
    void modelCapabilityShouldCoverFiveRoutingDomains() {
        assertEquals(5, ModelCapability.values().length);
        assertEquals("THINKING", ModelCapability.THINKING.name());
    }
}
