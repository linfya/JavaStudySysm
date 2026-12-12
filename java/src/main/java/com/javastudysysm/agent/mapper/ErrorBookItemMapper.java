package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.ErrorBookItemEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface ErrorBookItemMapper extends BaseMapper<ErrorBookItemEntity> {

    @Select("""
            SELECT id, user_id, exercise_id, submission_id, mastered, review_count, last_reviewed_at, mastered_at, note, created_at, updated_at, deleted
            FROM error_book_item
            WHERE user_id = #{userId} AND deleted = 0
            ORDER BY mastered ASC, created_at DESC
            """)
    List<ErrorBookItemEntity> findByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, exercise_id, submission_id, mastered, review_count, last_reviewed_at, mastered_at, note, created_at, updated_at, deleted
            FROM error_book_item
            WHERE id = #{id} AND user_id = #{userId} AND deleted = 0
            LIMIT 1
            """)
    ErrorBookItemEntity selectByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, exercise_id, submission_id, mastered, review_count, last_reviewed_at, mastered_at, note, created_at, updated_at, deleted
            FROM error_book_item
            WHERE user_id = #{userId} AND submission_id = #{submissionId} AND deleted = 0
            LIMIT 1
            """)
    ErrorBookItemEntity selectBySubmissionIdAndUserId(@Param("submissionId") Long submissionId, @Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*)
            FROM error_book_item
            WHERE user_id = #{userId} AND deleted = 0
            """)
    long countByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT COUNT(*)
            FROM error_book_item
            WHERE user_id = #{userId} AND mastered = 0 AND deleted = 0
            """)
    long countUnmasteredByUserId(@Param("userId") Long userId);
}
