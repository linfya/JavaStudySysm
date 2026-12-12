package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.KnowledgeChunkEntity;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface KnowledgeChunkMapper extends BaseMapper<KnowledgeChunkEntity> {

    @Select("""
            SELECT id, topic_id, chunk_no, title, content, embedding_ref, indexed_at, created_at
            FROM knowledge_chunk
            WHERE topic_id = #{topicId}
            ORDER BY chunk_no ASC
            """)
    List<KnowledgeChunkEntity> findByTopicId(@Param("topicId") Long topicId);

    @Delete("DELETE FROM knowledge_chunk WHERE topic_id = #{topicId}")
    int deleteByTopicId(@Param("topicId") Long topicId);

    @Select("SELECT COUNT(*) FROM knowledge_chunk")
    long countAll();

    @Select("SELECT COUNT(DISTINCT topic_id) FROM knowledge_chunk")
    long countIndexedTopics();
}
