package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.KnowledgeTopicEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface KnowledgeTopicMapper extends BaseMapper<KnowledgeTopicEntity> {

    @Select("""
            SELECT t.id, t.category_id, t.title, t.summary, t.content_markdown, t.difficulty, t.source_type, t.estimated_minutes, t.view_count, t.created_at, t.updated_at, t.deleted
            FROM knowledge_topic t
            INNER JOIN knowledge_category c ON c.id = t.category_id
            WHERE c.code = #{categoryCode} AND c.status = 'ENABLED' AND c.deleted = 0 AND t.deleted = 0
            ORDER BY t.difficulty ASC, t.id ASC
            """)
    List<KnowledgeTopicEntity> findByCategoryCode(@Param("categoryCode") String categoryCode);

    @Select("""
            SELECT id, category_id, title, summary, content_markdown, difficulty, source_type, estimated_minutes, view_count, created_at, updated_at, deleted
            FROM knowledge_topic
            WHERE id = #{id} AND deleted = 0
            LIMIT 1
            """)
    KnowledgeTopicEntity selectAvailableById(@Param("id") Long id);

    @Select("""
            SELECT t.id, t.category_id, t.title, t.summary, t.content_markdown, t.difficulty, t.source_type, t.estimated_minutes, t.view_count, t.created_at, t.updated_at, t.deleted
            FROM knowledge_topic t
            INNER JOIN knowledge_category c ON c.id = t.category_id
            WHERE c.status = 'ENABLED' AND c.deleted = 0 AND t.deleted = 0
            ORDER BY t.id ASC
            """)
    List<KnowledgeTopicEntity> findAllAvailable();

    @Select("""
            SELECT COUNT(*)
            FROM knowledge_topic t
            INNER JOIN knowledge_category c ON c.id = t.category_id
            WHERE c.status = 'ENABLED' AND c.deleted = 0 AND t.deleted = 0
            """)
    long countAvailableTopics();

    @Update("""
            UPDATE knowledge_topic
            SET view_count = view_count + 1
            WHERE id = #{id} AND deleted = 0
            """)
    int increaseViewCount(@Param("id") Long id);

    @Select("""
            SELECT t.id, t.category_id, t.title, t.summary, t.content_markdown, t.difficulty, t.source_type, t.estimated_minutes, t.view_count, t.created_at, t.updated_at, t.deleted
            FROM knowledge_topic t
            INNER JOIN knowledge_category c ON c.id = t.category_id
            WHERE c.status = 'ENABLED' AND c.deleted = 0 AND t.deleted = 0
              AND (t.title LIKE CONCAT('%', #{keyword}, '%')
                   OR t.summary LIKE CONCAT('%', #{keyword}, '%')
                   OR t.content_markdown LIKE CONCAT('%', #{keyword}, '%'))
            ORDER BY t.view_count DESC, t.id ASC
            LIMIT #{limit}
            """)
    List<KnowledgeTopicEntity> searchByKeyword(@Param("keyword") String keyword, @Param("limit") int limit);
}
