package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.LearnerMasteryEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface LearnerMasteryMapper extends BaseMapper<LearnerMasteryEntity> {

    @Select("""
            SELECT id, user_id, knowledge_point_id, mastery, evidence_count, correct_count, wrong_count,
                   last_evidence_summary, last_practiced_at, next_review_at, created_at, updated_at
            FROM learner_mastery
            WHERE user_id = #{userId}
            ORDER BY mastery ASC, id ASC
            """)
    List<LearnerMasteryEntity> findByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, knowledge_point_id, mastery, evidence_count, correct_count, wrong_count,
                   last_evidence_summary, last_practiced_at, next_review_at, created_at, updated_at
            FROM learner_mastery
            WHERE user_id = #{userId} AND knowledge_point_id = #{knowledgePointId}
            LIMIT 1
            """)
    LearnerMasteryEntity selectByUserAndPoint(@Param("userId") Long userId,
                                              @Param("knowledgePointId") Long knowledgePointId);

    /**
     * 原子 Upsert：并发场景下（练习提交与异步 Profiler 同时触发）避免唯一索引冲突与丢失更新。
     */
    @Insert("""
            INSERT INTO learner_mastery (
                user_id, knowledge_point_id, mastery, evidence_count, correct_count, wrong_count,
                last_evidence_summary, last_practiced_at, next_review_at, created_at, updated_at
            ) VALUES (
                #{userId}, #{knowledgePointId}, #{initialMastery}, 1, #{correctInc}, #{wrongInc},
                #{summary}, #{now}, #{initialNextReviewAt}, #{now}, #{now}
            )
            ON DUPLICATE KEY UPDATE
                mastery = LEAST(0.990, GREATEST(0.050, mastery + #{delta})),
                evidence_count = evidence_count + 1,
                correct_count = correct_count + #{correctInc},
                wrong_count = wrong_count + #{wrongInc},
                last_evidence_summary = #{summary},
                last_practiced_at = #{now},
                next_review_at = CASE
                    WHEN #{positive} = 0 OR LEAST(0.990, GREATEST(0.050, mastery + #{delta})) < 0.400
                        THEN DATE_ADD(#{now}, INTERVAL 1 DAY)
                    WHEN LEAST(0.990, GREATEST(0.050, mastery + #{delta})) < 0.650
                        THEN DATE_ADD(#{now}, INTERVAL 3 DAY)
                    WHEN LEAST(0.990, GREATEST(0.050, mastery + #{delta})) < 0.850
                        THEN DATE_ADD(#{now}, INTERVAL 7 DAY)
                    ELSE DATE_ADD(#{now}, INTERVAL 14 DAY)
                END,
                updated_at = #{now}
            """)
    int upsertObservation(@Param("userId") Long userId,
                          @Param("knowledgePointId") Long knowledgePointId,
                          @Param("initialMastery") BigDecimal initialMastery,
                          @Param("delta") BigDecimal delta,
                          @Param("positive") boolean positive,
                          @Param("correctInc") int correctInc,
                          @Param("wrongInc") int wrongInc,
                          @Param("summary") String summary,
                          @Param("now") LocalDateTime now,
                          @Param("initialNextReviewAt") LocalDateTime initialNextReviewAt);
}
