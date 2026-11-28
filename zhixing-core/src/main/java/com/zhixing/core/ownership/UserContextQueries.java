package com.zhixing.core.ownership;

import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaMessage;
import com.zhixing.dao.entity.QaSession;
import com.zhixing.dao.entity.TraceRun;

import java.util.List;

/** 用户查询入口：所有结果仅限当前用户，ADMIN 在此也没有额外权限。 */
public interface UserContextQueries {

    List<QaSession> sessions(int limit);

    List<QaMessage> messages(long sessionId);

    List<AgentRun> runs(Long sessionId);

    TraceRun trace(long traceId);

    List<TraceRun> traces(String bizType, int limit, long offset);

    long countTraces(String bizType);
}
