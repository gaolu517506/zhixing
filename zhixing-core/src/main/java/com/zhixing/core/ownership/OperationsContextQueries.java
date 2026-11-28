package com.zhixing.core.ownership;

import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceRun;

import java.util.List;

/** 独立 ADMIN 运维只读；每个方法都先验证角色，再访问数据库。 */
public interface OperationsContextQueries {

    List<QaSession> sessions(int limit);

    List<QaMessage> messages(long sessionId);

    AgentRun run(long runId);

    List<AgentRun> runs(Long sessionId, int limit);

    TraceRun trace(long traceId);

    List<TraceRun> traces(String bizType, int limit, long offset);

    long countTraces(String bizType);
}
