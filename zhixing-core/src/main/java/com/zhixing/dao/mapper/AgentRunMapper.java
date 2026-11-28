package com.zhixing.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.dao.entity.AgentRun;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface AgentRunMapper extends BaseMapper<AgentRun> {

    @Select("SELECT r.* FROM agent_run r JOIN qa_session s ON s.id = r.session_id "
            + "WHERE r.id = #{id} AND r.user_id = #{userId} AND s.user_id = #{userId} "
            + "AND r.user_id = s.user_id")
    AgentRun selectOwnedById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT r.* FROM agent_run r JOIN qa_session s ON s.id = r.session_id "
            + "WHERE r.user_id = #{userId} AND s.user_id = #{userId} AND r.user_id = s.user_id "
            + "AND (#{sessionId} IS NULL OR r.session_id = #{sessionId}) ORDER BY r.id DESC")
    List<AgentRun> selectOwnedList(@Param("userId") Long userId, @Param("sessionId") Long sessionId);

    /** 并发 confirm 只有一个成功；属主与所属会话必须在 CAS 当下仍一致。 */
    @Update("UPDATE agent_run r SET status = 'RUNNING', pending_tool = NULL, updated_at = now() "
            + "WHERE r.id = #{id} AND r.user_id = #{userId} AND r.status = 'WAITING_CONFIRM' "
            + "AND EXISTS (SELECT 1 FROM qa_session s WHERE s.id = r.session_id AND s.user_id = r.user_id)")
    int resumeFromConfirm(@Param("id") Long id, @Param("userId") Long userId);

    @Update("UPDATE agent_run r SET status = 'CANCELLED', updated_at = now() "
            + "WHERE r.id = #{id} AND r.user_id = #{userId} AND r.status = 'RUNNING' "
            + "AND EXISTS (SELECT 1 FROM qa_session s WHERE s.id = r.session_id AND s.user_id = r.user_id)")
    int cancelRunning(@Param("id") Long id, @Param("userId") Long userId);
}
