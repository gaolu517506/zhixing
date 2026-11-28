package com.zhixing.core.memory;

import cn.hutool.core.util.IdUtil;
import com.zhixing.core.ownership.OwnedSession;
import com.zhixing.dao.entity.AgentMemory;
import com.zhixing.dao.mapper.AgentMemoryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/** 用户私有三动作写入；单操作失败只告警，跨属主目标始终零副作用。 */
@Slf4j
@Component
public class MemoryWriter {

    private final AgentMemoryMapper mapper;

    public MemoryWriter(AgentMemoryMapper mapper) {
        this.mapper = mapper;
    }

    public void apply(List<MemoryOp> ops, OwnedSession sourceSession) {
        for (MemoryOp op : ops) {
            try {
                switch (op.action()) {
                    case MemoryOp.ADD -> insertActive(op.content(), sourceSession);
                    case MemoryOp.SUPERSEDE -> supersede(op.targetId(), op.content(), sourceSession);
                    case MemoryOp.RETRACT -> mapper.retractOwned(op.targetId(), sourceSession.ownerUserId());
                    default -> log.warn("未知记忆操作，跳过: {}", op.action());
                }
            } catch (Exception e) {
                log.warn("记忆操作落库失败 action={} targetId={}: {}", op.action(), op.targetId(), e.getMessage());
            }
        }
    }

    private void insertActive(String content, OwnedSession sourceSession) {
        AgentMemory memory = new AgentMemory();
        memory.setId(IdUtil.getSnowflakeNextId());
        memory.setContent(content);
        memory.setStatus("ACTIVE");
        memory.setUserId(sourceSession.ownerUserId());
        memory.setSourceSessionId(sourceSession.id());
        memory.setCreatedAt(LocalDateTime.now());
        memory.setUpdatedAt(LocalDateTime.now());
        mapper.insert(memory);
    }

    private void supersede(Long targetId, String newContent, OwnedSession sourceSession) {
        mapper.supersedeOwned(targetId, IdUtil.getSnowflakeNextId(), newContent,
                sourceSession.ownerUserId(), sourceSession.id());
    }
}
