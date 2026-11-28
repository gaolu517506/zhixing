package com.zhixing.core.memory;

import cn.hutool.core.util.StrUtil;
import com.zhixing.config.MemoryProperties;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.dao.entity.AgentMemory;
import com.zhixing.dao.mapper.AgentMemoryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

/** 用户私有长期记忆：读取、仲裁与写入共享同一 userId，失败静默不阻塞主链路。 */
@Slf4j
@Service
public class LongTermMemoryService implements PersonalMemory {

    private static final int INJECTION_CHAR_LIMIT = 2000;

    private final MemoryArbiter arbiter;
    private final MemoryWriter writer;
    private final AgentMemoryMapper memoryMapper;
    private final MemoryProperties props;
    private final Executor memoryPool;

    public LongTermMemoryService(MemoryArbiter arbiter, MemoryWriter writer,
                                 AgentMemoryMapper memoryMapper, MemoryProperties props,
                                 @Qualifier("memory-pool") Executor memoryPool) {
        this.arbiter = arbiter;
        this.writer = writer;
        this.memoryMapper = memoryMapper;
        this.props = props;
        this.memoryPool = memoryPool;
    }

    /** 回合收尾触发：同步捕获属主，异步任务不得依赖 ThreadLocal。 */
    @Override
    public void arbitrateQuietlyAsync(OwnedSession session, String userContent, String assistantContent) {
        try {
            if (!props.getLongTerm().isEnabled()
                    || StrUtil.isBlank(userContent) || StrUtil.isBlank(assistantContent)) {
                return;
            }
            long userId = session.ownerUserId();
            long sessionId = session.id();
            memoryPool.execute(() -> {
                try {
                    List<AgentMemory> active = activeMemories(userId);
                    List<Turn> turns = List.of(new Turn("user", userContent), new Turn("assistant", assistantContent));
                    List<MemoryOp> ops = arbiter.arbitrate(active, turns);
                    if (ops.isEmpty()) {
                        return;
                    }
                    writer.apply(ops, session);
                    log.info("长期记忆仲裁完成 userId={} sessionId={} ops={}", userId, sessionId,
                            ops.stream().map(MemoryOp::action).toList());
                } catch (Exception e) {
                    log.warn("长期记忆仲裁任务失败（静默放弃）userId={} sessionId={}: {}", userId, sessionId, e.getMessage());
                }
            });
        } catch (Exception e) {
            log.warn("长期记忆仲裁触发失败（静默放弃）: {}", e.getMessage());
        }
    }

    /** 注入块；仅本人 ACTIVE，开关关闭、无可用记忆或异常均返回 null。 */
    @Override
    public String injectionBlock(OwnedSession session) {
        try {
            if (!props.getLongTerm().isEnabled()) {
                return null;
            }
            List<AgentMemory> active = activeMemories(session.ownerUserId());
            if (active.isEmpty()) {
                return null;
            }
            String body = active.stream()
                    .map(m -> "- " + m.getContent())
                    .collect(Collectors.joining("\n"));
            String block = "【已知用户偏好】\n" + body;
            return block.length() <= INJECTION_CHAR_LIMIT
                    ? block
                    : block.substring(0, INJECTION_CHAR_LIMIT);
        } catch (Exception e) {
            log.warn("长期记忆注入块构建失败（按无记忆处理）: {}", e.getMessage());
            return null;
        }
    }

    private List<AgentMemory> activeMemories(long userId) {
        return memoryMapper.selectActiveByUser(userId, Math.max(1, props.getLongTerm().getMaxInject()));
    }
}
