package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ExerciseQuestionMapper extends BaseMapper<ExerciseQuestionEntity> {

    @Select("""
            SELECT id, category_code, difficulty, title, prompt, hint, reference_answer, analysis, score, status, created_at, updated_at, deleted
            FROM exercise_question
            WHERE status = 'ENABLED' AND deleted = 0
            ORDER BY category_code ASC, difficulty ASC, created_at ASC
            """)
    List<ExerciseQuestionEntity> findAllEnabled();

    @Select("""
            <script>
            SELECT id, category_code, difficulty, title, prompt, hint, reference_answer, analysis, score, status, created_at, updated_at, deleted
            FROM exercise_question
            WHERE status = 'ENABLED' AND deleted = 0
            <if test='categoryCode != null and categoryCode != ""'>
                AND category_code = #{categoryCode}
            </if>
            <if test='difficulty != null and difficulty != ""'>
                AND difficulty = #{difficulty}
            </if>
            ORDER BY created_at ASC
            </script>
            """)
    List<ExerciseQuestionEntity> findEnabledByFilters(@Param("categoryCode") String categoryCode,
                                                      @Param("difficulty") String difficulty);

    @Select("""
            SELECT id, category_code, difficulty, title, prompt, hint, reference_answer, analysis, score, status, created_at, updated_at, deleted
            FROM exercise_question
            WHERE id = #{id} AND status = 'ENABLED' AND deleted = 0
            LIMIT 1
            """)
    ExerciseQuestionEntity selectEnabledById(@Param("id") Long id);
}
