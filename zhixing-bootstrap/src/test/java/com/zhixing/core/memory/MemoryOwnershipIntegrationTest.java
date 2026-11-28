package com.zhixing.core.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zhixing.TestAuth;
import com.zhixing.config.MemoryProperties;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.core.ownership.UserTurnContexts;
import com.zhixing.dao.entity.AgentMemory;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.mapper.AgentMemoryMapper;
import com.zhixing.dao.mapper.AuthSessionMapper;
import com.zhixing.dao.mapper.AuthUserMapper;
import com.zhixing.dao.mapper.QaSessionMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MemoryOwnershipIntegrationTest {

    @Autowired
    private AgentMemoryMapper memoryMapper;
    @Autowired
    private QaSessionMapper sessionMapper;
    @Autowired
    private AuthUserMapper authUserMapper;
    @Autowired
    private AuthSessionMapper authSessionMapper;
    @Autowired
    private UserTurnContexts turnContexts;
    @Autowired
    private LongTermMemoryService longTermMemory;
    @Autowired
    private MemoryWriter writer;
    @Autowired
    private MemoryProperties props;

    private TestAuth.SeededUser userA;
    private TestAuth.SeededUser userB;
    private OwnedSession sessionA;
    private OwnedSession sessionB;
    private long targetAId;
    private String tag;

    @BeforeEach
    void seed() {
        tag = "memory-ownership-" + System.nanoTime();
        userA = TestAuth.seed(authUserMapper, authSessionMapper, tag + "-a", "USER");
        userB = TestAuth.seed(authUserMapper, authSessionMapper, tag + "-b", "USER");
        props.getLongTerm().setEnabled(true);
        com.zhixing.common.auth.AuthContext.set(new com.zhixing.common.auth.CurrentUser(
                userA.id(), userA.username(), "USER", com.zhixing.common.auth.AuthChannel.WEB));
        sessionA = turnContexts.createSession("A");
        com.zhixing.common.auth.AuthContext.set(new com.zhixing.common.auth.CurrentUser(
                userB.id(), userB.username(), "USER", com.zhixing.common.auth.AuthChannel.WEB));
        sessionB = turnContexts.createSession("B");

        writer.apply(List.of(new MemoryOp("ADD", null, tag + "-A-secret")), sessionA);
        writer.apply(List.of(new MemoryOp("ADD", null, tag + "-B-secret")), sessionB);
        AgentMemory target = memoryMapper.selectActiveByUser(userA.id(), 20).get(0);
        targetAId = target.getId();

        AgentMemory quarantined = new AgentMemory();
        quarantined.setId(cn.hutool.core.util.IdUtil.getSnowflakeNextId());
        quarantined.setContent(tag + "-quarantined-secret");
        quarantined.setStatus("QUARANTINED");
        quarantined.setUserId(userA.id());
        quarantined.setSourceSessionId(sessionA.id());
        quarantined.setCreatedAt(LocalDateTime.now());
        quarantined.setUpdatedAt(LocalDateTime.now());
        memoryMapper.insert(quarantined);
    }

    @AfterEach
    void cleanup() {
        memoryMapper.delete(new LambdaQueryWrapper<AgentMemory>()
                .like(AgentMemory::getContent, tag));
        sessionMapper.deleteById(sessionA.id());
        sessionMapper.deleteById(sessionB.id());
        TestAuth.cleanup(authUserMapper, authSessionMapper, userA);
        TestAuth.cleanup(authUserMapper, authSessionMapper, userB);
        com.zhixing.common.auth.AuthContext.clear();
        props.getLongTerm().setEnabled(false);
    }

    @Test
    void 注入严格本人且QUARANTINED不进入提示词() {
        String blockA = longTermMemory.injectionBlock(sessionA);
        String blockB = longTermMemory.injectionBlock(sessionB);

        assertThat(blockA).contains(tag + "-A-secret")
                .doesNotContain(tag + "-B-secret", tag + "-quarantined-secret");
        assertThat(blockB).contains(tag + "-B-secret")
                .doesNotContain(tag + "-A-secret", tag + "-quarantined-secret");
    }

    @Test
    void 跨用户supersedeRetarget零副作用且不产生replacement() {
        long before = memoryMapper.selectCount(new LambdaQueryWrapper<AgentMemory>()
                .like(AgentMemory::getContent, tag));

        writer.apply(List.of(
                new MemoryOp("SUPERSEDE", targetAId, tag + "-B-replacement"),
                new MemoryOp("RETRACT", targetAId, null)), sessionB);

        AgentMemory target = memoryMapper.selectById(targetAId);
        assertThat(target.getStatus()).isEqualTo("ACTIVE");
        assertThat(memoryMapper.selectCount(new LambdaQueryWrapper<AgentMemory>()
                .like(AgentMemory::getContent, tag))).isEqualTo(before);
    }
}
