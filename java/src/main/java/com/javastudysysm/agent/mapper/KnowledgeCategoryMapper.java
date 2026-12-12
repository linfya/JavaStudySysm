package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.KnowledgeCategoryEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface KnowledgeCategoryMapper extends BaseMapper<KnowledgeCategoryEntity> {

    @Select("""
            SELECT id, code, name, description, sort_no, status, created_at, updated_at, deleted
            FROM knowledge_category
            WHERE status = 'ENABLED' AND deleted = 0
            ORDER BY sort_no ASC, id ASC
            """)
    List<KnowledgeCategoryEntity> findAllEnabled();

    @Select("""
            SELECT id, code, name, description, sort_no, status, created_at, updated_at, deleted
            FROM knowledge_category
            WHERE code = #{code} AND status = 'ENABLED' AND deleted = 0
            LIMIT 1
            """)
    KnowledgeCategoryEntity selectEnabledByCode(@Param("code") String code);

    @Select("""
            SELECT id, code, name, description, sort_no, status, created_at, updated_at, deleted
            FROM knowledge_category
            WHERE id = #{id} AND status = 'ENABLED' AND deleted = 0
            LIMIT 1
            """)
    KnowledgeCategoryEntity selectEnabledById(@Param("id") Long id);
}
