package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.AgentStepEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AgentStepMapper extends BaseMapper<AgentStepEntity> {

    @Select("""
            SELECT id, run_id, seq_no, agent, agent_name, step_type, provider, model, fallback_used, status,
                   input_summary, output_summary, detail_json, prompt_tokens, completion_tokens, total_tokens,
                   latency_ms, created_at
            FROM agent_step
            WHERE run_id = #{runId}
            ORDER BY seq_no ASC, id ASC
            """)
    List<AgentStepEntity> findByRunIdOrderBySeqNoAsc(@Param("runId") String runId);
}
