package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.StudyPlanTaskEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface StudyPlanTaskMapper extends BaseMapper<StudyPlanTaskEntity> {

    @Select("""
            SELECT t.id, t.phase_id, t.task_no, t.content, t.is_completed, t.completed_at, t.created_at, t.updated_at
            FROM study_plan_task t
            JOIN study_plan_phase p ON p.id = t.phase_id
            WHERE p.plan_id = #{planId}
            ORDER BY p.phase_no ASC, t.task_no ASC
            """)
    List<StudyPlanTaskEntity> findByPlanIdOrderByPhaseNoAscTaskNoAsc(@Param("planId") Long planId);

    @Select("""
            SELECT t.id, t.phase_id, t.task_no, t.content, t.is_completed, t.completed_at, t.created_at, t.updated_at
            FROM study_plan_task t
            JOIN study_plan_phase p ON p.id = t.phase_id
            JOIN study_plan sp ON sp.id = p.plan_id
            WHERE t.id = #{taskId} AND p.plan_id = #{planId} AND sp.user_id = #{userId} AND sp.deleted = 0
            LIMIT 1
            """)
    StudyPlanTaskEntity selectByIdAndPlanIdAndUserId(@Param("taskId") Long taskId,
                                                     @Param("planId") Long planId,
                                                     @Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*)
            FROM study_plan_task t
            JOIN study_plan_phase p ON p.id = t.phase_id
            JOIN study_plan sp ON sp.id = p.plan_id
            WHERE sp.user_id = #{userId} AND sp.deleted = 0
            """)
    long countByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*)
            FROM study_plan_task t
            JOIN study_plan_phase p ON p.id = t.phase_id
            JOIN study_plan sp ON sp.id = p.plan_id
            WHERE sp.user_id = #{userId} AND sp.deleted = 0 AND t.is_completed = 1
            """)
    long countCompletedByUserId(@Param("userId") Long userId);
}
