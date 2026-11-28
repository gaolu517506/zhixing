package com.zhixing.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zhixing.dao.entity.QaSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface QaSessionMapper extends BaseMapper<QaSession> {

    @Select("SELECT * FROM qa_session WHERE id = #{id} AND user_id = #{userId}")
    QaSession selectOwnedById(@Param("id") Long id, @Param("userId") Long userId);

    @Select("SELECT * FROM qa_session WHERE user_id = #{userId} ORDER BY id DESC LIMIT #{limit}")
    List<QaSession> selectOwnedList(@Param("userId") Long userId, @Param("limit") int limit);

    @Update("UPDATE qa_session SET summary_text = #{summary}, summarized_msg_id = #{summarizedMsgId}, "
            + "updated_at = now() WHERE id = #{id} AND user_id = #{userId}")
    int updateOwnedSummary(@Param("id") Long id, @Param("userId") Long userId,
                           @Param("summary") String summary, @Param("summarizedMsgId") Long summarizedMsgId);
}
