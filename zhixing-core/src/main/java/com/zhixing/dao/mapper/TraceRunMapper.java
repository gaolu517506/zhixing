package com.zhixing.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.dao.entity.TraceRun;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface TraceRunMapper extends BaseMapper<TraceRun> {

    @Select("SELECT t.* FROM trace_run t JOIN qa_session s ON s.id = t.biz_id WHERE t.id = #{id} AND "
            + "s.user_id = #{userId} AND (t.biz_type = 'QA' OR (t.biz_type = 'AGENT' AND EXISTS ("
            + "SELECT 1 FROM agent_run r WHERE r.id = t.id AND r.session_id = s.id AND r.user_id = s.user_id)))" )
    TraceRun selectOwnedById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT t.* FROM trace_run t JOIN qa_session s ON s.id = t.biz_id WHERE "
            + "s.user_id = #{userId} AND (t.biz_type = 'QA' OR (t.biz_type = 'AGENT' AND EXISTS ("
            + "SELECT 1 FROM agent_run r WHERE r.id = t.id AND r.session_id = s.id AND r.user_id = s.user_id))) "
            + "AND (#{bizType} IS NULL OR t.biz_type = #{bizType}) "
            + "ORDER BY t.id DESC LIMIT #{limit} OFFSET #{offset}")
    List<TraceRun> selectOwnedList(@Param("userId") Long userId, @Param("bizType") String bizType,
                                   @Param("limit") int limit, @Param("offset") long offset);

    @Select("SELECT COUNT(*) FROM trace_run t JOIN qa_session s ON s.id = t.biz_id WHERE "
            + "s.user_id = #{userId} AND (t.biz_type = 'QA' OR (t.biz_type = 'AGENT' AND EXISTS ("
            + "SELECT 1 FROM agent_run r WHERE r.id = t.id AND r.session_id = s.id AND r.user_id = s.user_id))) "
            + "AND (#{bizType} IS NULL OR t.biz_type = #{bizType})")
    long countOwned(@Param("userId") Long userId, @Param("bizType") String bizType);
}
