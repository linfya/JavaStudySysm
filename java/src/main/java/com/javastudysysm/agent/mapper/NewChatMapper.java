package com.javastudysysm.agent.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ChatMessageEntity;

import java.util.List;

@Mapper
public interface NewChatMapper extends BaseMapper<ChatMessageEntity> {

    @Select("""
            SELECT m.id, m.conversation_id, m.role, m.content, m.seq_no, m.status, m.skill_code, m.created_at
            FROM chat_message m
            INNER JOIN chat_conversation c ON c.id = m.conversation_id
            WHERE c.user_id = #{userId} AND c.deleted = 0
            ORDER BY m.created_at DESC
            LIMIT #{limit}
            """)
    List<ChatMessageEntity> findRecentByUserId(@Param("userId") Long userId, @Param("limit") int limit);
}
