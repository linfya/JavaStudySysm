package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.AgentRunEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface AgentRunMapper extends BaseMapper<AgentRunEntity> {

    @Select("""
            SELECT id, run_id, user_id, conversation_id, workflow, status, input_summary, output_summary,
                   prompt_tokens, completion_tokens, total_tokens, latency_ms, error_message, created_at, finished_at
            FROM agent_run
            WHERE run_id = #{runId} AND user_id = #{userId}
            LIMIT 1
            """)
    AgentRunEntity selectByRunIdAndUserId(@Param("runId") String runId, @Param("userId") Long userId);

    @Select("""
            <script>
            SELECT id, run_id, user_id, conversation_id, workflow, status, input_summary, output_summary,
                   prompt_tokens, completion_tokens, total_tokens, latency_ms, error_message, created_at, finished_at
            FROM agent_run
            WHERE user_id = #{userId}
            <if test="conversationId != null">
              AND conversation_id = #{conversationId}
            </if>
            <if test="workflow != null and workflow != ''">
              AND workflow = #{workflow}
            </if>
            ORDER BY created_at DESC, id DESC
            LIMIT #{limit}
            </script>
            """)
    List<AgentRunEntity> findRecentByUser(@Param("userId") Long userId,
                                          @Param("conversationId") Long conversationId,
                                          @Param("workflow") String workflow,
                                          @Param("limit") int limit);

    @Update("""
            UPDATE agent_run
            SET status = #{status},
                output_summary = #{outputSummary},
                error_message = #{errorMessage},
                prompt_tokens = #{promptTokens},
                completion_tokens = #{completionTokens},
                total_tokens = #{totalTokens},
                latency_ms = #{latencyMs},
                finished_at = #{finishedAt}
            WHERE run_id = #{runId}
            """)
    int updateRunFinish(@Param("runId") String runId,
                        @Param("status") String status,
                        @Param("outputSummary") String outputSummary,
                        @Param("errorMessage") String errorMessage,
                        @Param("promptTokens") int promptTokens,
                        @Param("completionTokens") int completionTokens,
                        @Param("totalTokens") int totalTokens,
                        @Param("latencyMs") long latencyMs,
                        @Param("finishedAt") LocalDateTime finishedAt);
}
