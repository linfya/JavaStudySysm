package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.StudyPlanPhaseEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StudyPlanPhaseMapper extends BaseMapper<StudyPlanPhaseEntity> {

    @Select("""
            SELECT id, plan_id, phase_no, title, description, created_at, updated_at
            FROM study_plan_phase
            WHERE plan_id = #{planId}
            ORDER BY phase_no ASC
            """)
    List<StudyPlanPhaseEntity> findByPlanIdOrderByPhaseNoAsc(@Param("planId") Long planId);
}
