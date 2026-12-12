package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.LearnerMasteryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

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
}
