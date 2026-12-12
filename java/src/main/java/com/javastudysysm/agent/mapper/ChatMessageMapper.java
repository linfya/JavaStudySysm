package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ChatMessageEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Optional;

@Mapper
public interface ChatMessageMapper extends BaseMapper<ChatMessageEntity> {

    @Select("""
            SELECT id, conversation_id, role, content, seq_no, status, skill_code, created_at
            FROM chat_message
            WHERE conversation_id = #{conversationId}
            ORDER BY seq_no ASC
            """)
    List<ChatMessageEntity> findByConversationIdOrderBySeqNoAsc(@Param("conversationId") Long conversationId);

    @Select("""
            SELECT id, conversation_id, role, content, seq_no, status, skill_code, created_at
            FROM chat_message
            WHERE conversation_id = #{conversationId}
            ORDER BY seq_no DESC
            LIMIT 1
            """)
    ChatMessageEntity selectTopByConversationIdOrderBySeqNoDesc(@Param("conversationId") Long conversationId);

    default Optional<ChatMessageEntity> findTopByConversationIdOrderBySeqNoDesc(Long conversationId) {
        return Optional.ofNullable(selectTopByConversationIdOrderBySeqNoDesc(conversationId));
    }

    @Select("""
            <script>
            SELECT id, conversation_id, role, content, seq_no, status, skill_code, created_at
            FROM chat_message
            WHERE conversation_id = #{conversationId}
            ORDER BY seq_no DESC
            LIMIT #{limit}
            </script>
            """)
    List<ChatMessageEntity> findRecentByConversationId(@Param("conversationId") Long conversationId, @Param("limit") Integer limit);
}
