package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.KnowledgePointEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface KnowledgePointMapper extends BaseMapper<KnowledgePointEntity> {

    @Select("""
            SELECT id, code, name, category_code, description, sort_no, created_at
            FROM knowledge_point
            ORDER BY sort_no ASC, id ASC
            """)
    List<KnowledgePointEntity> findAllOrdered();

    @Select("""
            SELECT id, code, name, category_code, description, sort_no, created_at
            FROM knowledge_point
            WHERE code = #{code}
            LIMIT 1
            """)
    KnowledgePointEntity selectByCode(@Param("code") String code);
}
