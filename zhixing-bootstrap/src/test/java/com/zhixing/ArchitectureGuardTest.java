package com.zhixing;

import com.zhixing.controller.TraceController;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 反射级架构守卫：防止归属旁路在后续迭代中被无意加回。 */
class ArchitectureGuardTest {

    @Test
    void OwnedCapability构造器不公开() {
        for (Class<?> type : List.of(
                com.zhixing.core.ownership.OwnedSession.class,
                com.zhixing.core.ownership.OwnedRun.class)) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertThat(Modifier.isPublic(constructor.getModifiers()))
                        .as("%s 构造器必须保持包私有", type.getSimpleName())
                        .isFalse();
            }
        }
    }

    @Test
    void TraceController不直接依赖TraceRunMapper() {
        for (Field field : TraceController.class.getDeclaredFields()) {
            assertThat(field.getType().getName())
                    .as("TraceController 禁止注入 %s", field.getType().getSimpleName())
                    .doesNotContain("Mapper");
        }
    }

    @Test
    void 确认恢复资格已上移到ownershipSeam() {
        assertThat(Arrays.stream(com.zhixing.core.agent.ConfirmManager.class.getDeclaredMethods())
                .noneMatch(m -> m.getName().equals("loadResumable")))
                .as("ConfirmManager 不得再提供裸 ID loadResumable")
                .isTrue();
    }

    @Test
    void 长期记忆公开入口必须携带OwnedSession() {
        for (Method method : com.zhixing.core.memory.LongTermMemoryService.class.getDeclaredMethods()) {
            if (!method.getName().equals("injectionBlock") && !method.getName().equals("arbitrateQuietlyAsync")) {
                continue;
            }
            assertThat(method.getParameterCount())
                    .as("LongTermMemoryService.%s 必须接收 OwnedSession", method.getName())
                    .isGreaterThan(0);
            assertThat(method.getParameterTypes()[0])
                    .as("LongTermMemoryService.%s 首参必须是 OwnedSession", method.getName())
                    .isEqualTo(com.zhixing.core.ownership.OwnedSession.class);
        }
    }

    @Test
    void confirmCAS必须带属主条件() throws Exception {
        Method resume = com.zhixing.dao.mapper.AgentRunMapper.class
                .getDeclaredMethod("resumeFromConfirm", Long.class, Long.class);
        assertThat(resume.getParameterCount()).isEqualTo(2);
    }

    @Test
    void 用户归属适配器同时承载写与查询() {
        Class<?> adapter = com.zhixing.core.ownership.MyBatisUserTurnContexts.class;
        assertThat(com.zhixing.core.ownership.UserTurnContexts.class.isAssignableFrom(adapter)).isTrue();
        assertThat(com.zhixing.core.ownership.UserContextQueries.class.isAssignableFrom(adapter)).isTrue();
    }
}
