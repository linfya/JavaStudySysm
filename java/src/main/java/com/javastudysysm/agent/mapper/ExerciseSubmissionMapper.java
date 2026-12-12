package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ExerciseSubmissionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ExerciseSubmissionMapper extends BaseMapper<ExerciseSubmissionEntity> {

    @Select("""
            SELECT id, user_id, exercise_id, answer_text, score, is_correct, comment_text, explanation_text, suggestions_json, submitted_at, created_at
            FROM exercise_submission
            WHERE id = #{id} AND user_id = #{userId}
            LIMIT 1
            """)
    ExerciseSubmissionEntity selectByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, exercise_id, answer_text, score, is_correct, comment_text, explanation_text, suggestions_json, submitted_at, created_at
            FROM exercise_submission
            WHERE id = #{submissionId} AND exercise_id = #{exerciseId} AND user_id = #{userId}
            LIMIT 1
            """)
    ExerciseSubmissionEntity selectByExerciseIdAndUserId(@Param("submissionId") Long submissionId,
                                                         @Param("exerciseId") Long exerciseId,
                                                         @Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, exercise_id, answer_text, score, is_correct, comment_text, explanation_text, suggestions_json, submitted_at, created_at
            FROM exercise_submission
            WHERE user_id = #{userId}
            ORDER BY submitted_at DESC
            LIMIT #{limit}
            """)
    List<ExerciseSubmissionEntity> findRecentByUserId(@Param("userId") Long userId, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(*)
            FROM exercise_submission
            WHERE user_id = #{userId}
            """)
    long countByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*)
            FROM exercise_submission
            WHERE user_id = #{userId} AND is_correct = 1
            """)
    long countCorrectByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT exercise_id AS exerciseId, COUNT(*) AS submissionCount
            FROM exercise_submission
            WHERE user_id = #{userId}
            GROUP BY exercise_id
            """)
    List<ExerciseSubmissionCount> countGroupByExerciseId(@Param("userId") Long userId);

    record ExerciseSubmissionCount(Long exerciseId, Integer submissionCount) {
    }
}
