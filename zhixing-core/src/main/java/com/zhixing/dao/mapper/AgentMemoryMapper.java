package com.zhixing.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.dao.entity.AgentMemory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface AgentMemoryMapper extends BaseMapper<AgentMemory> {

    @Select("SELECT * FROM agent_memory WHERE user_id = #{userId} AND status = 'ACTIVE' "
            + "ORDER BY updated_at DESC LIMIT #{limit}")
    List<AgentMemory> selectActiveByUser(@Param("userId") Long userId, @Param("limit") int limit);

    /**
     * 原子 SUPERSEDE：目标必须属于当前用户且为 ACTIVE；目标不存在时 replacement 也不会插入。
     */
    @Update("WITH target AS ("
            + " SELECT id FROM agent_memory WHERE id = #{targetId} AND user_id = #{userId} AND status = 'ACTIVE' FOR UPDATE"
            + "), replacement AS ("
            + " INSERT INTO agent_memory (id, content, status, user_id, source_session_id, created_at, updated_at)"
            + " SELECT #{newId}, #{content}, 'ACTIVE', #{userId}, #{sourceSessionId}, now(), now() FROM target RETURNING id"
            + ") "
            + "UPDATE agent_memory m SET status = 'SUPERSEDED', superseded_by = #{newId}, updated_at = now() "
            + "WHERE m.id IN (SELECT id FROM target)")
    int supersedeOwned(@Param("targetId") Long targetId, @Param("newId") Long newId,
                       @Param("content") String content, @Param("userId") Long userId,
                       @Param("sourceSessionId") Long sourceSessionId);

    @Update("UPDATE agent_memory SET status = 'RETRACTED', updated_at = now() "
            + "WHERE id = #{id} AND user_id = #{userId} AND status = 'ACTIVE'")
    int retractOwned(@Param("id") Long id, @Param("userId") Long userId);
}
