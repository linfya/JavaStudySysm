package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ConversationEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ConversationMapper extends BaseMapper<ConversationEntity> {

    @Select("""
            SELECT id, user_id, client_id, title, skill_code, last_message_preview, message_count, deleted, created_at, updated_at, last_active_at
            FROM chat_conversation
            WHERE user_id = #{userId} AND deleted = 0
            ORDER BY last_active_at DESC
            """)
    List<ConversationEntity> findByUserIdAndDeletedFalseOrderByLastActiveAtDesc(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, client_id, title, skill_code, last_message_preview, message_count, deleted, created_at, updated_at, last_active_at
            FROM chat_conversation
            WHERE id = #{id} AND user_id = #{userId} AND deleted = 0
            LIMIT 1
            """)
    ConversationEntity selectByIdAndUserIdAndDeletedFalse(@Param("id") Long id, @Param("userId") Long userId);

    default Optional<ConversationEntity> findByIdAndUserIdAndDeletedFalse(Long id, Long userId) {
        return Optional.ofNullable(selectByIdAndUserIdAndDeletedFalse(id, userId));
    }
}
