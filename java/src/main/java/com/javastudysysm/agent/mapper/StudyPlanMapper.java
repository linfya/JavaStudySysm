package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.StudyPlanEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StudyPlanMapper extends BaseMapper<StudyPlanEntity> {

    @Select("""
            SELECT id, user_id, title, summary, base_level, goal, estimated_weeks, daily_hours, status, current_phase_no, generated_by, started_at, ended_at, created_at, updated_at, deleted
            FROM study_plan
            WHERE user_id = #{userId} AND deleted = 0
            ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END, created_at DESC
            """)
    List<StudyPlanEntity> selectByUserIdOrderByStatusAndCreatedAtDesc(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, title, summary, base_level, goal, estimated_weeks, daily_hours, status, current_phase_no, generated_by, started_at, ended_at, created_at, updated_at, deleted
            FROM study_plan
            WHERE user_id = #{userId} AND status = 'ACTIVE' AND deleted = 0
            ORDER BY created_at DESC
            LIMIT 1
            """)
    StudyPlanEntity selectCurrentActiveByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, title, summary, base_level, goal, estimated_weeks, daily_hours, status, current_phase_no, generated_by, started_at, ended_at, created_at, updated_at, deleted
            FROM study_plan
            WHERE id = #{planId} AND user_id = #{userId} AND deleted = 0
            LIMIT 1
            """)
    StudyPlanEntity selectByIdAndUserId(@Param("planId") Long planId, @Param("userId") Long userId);
}
