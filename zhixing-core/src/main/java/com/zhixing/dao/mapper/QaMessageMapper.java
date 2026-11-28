package com.zhixing.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.dao.entity.QaMessage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface QaMessageMapper extends BaseMapper<QaMessage> {

    @Select("SELECT m.* FROM qa_message m JOIN qa_session s ON s.id = m.session_id "
            + "WHERE m.session_id = #{sessionId} AND s.user_id = #{userId} ORDER BY m.id")
    List<QaMessage> selectOwnedMessages(@Param("sessionId") Long sessionId, @Param("userId") Long userId);
}
