package com.javastudysysm.agent.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.javastudysysm.agent.entity.UserCollectionEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface UserCollectionMapper extends BaseMapper<UserCollectionEntity> {

    @Select("""
            SELECT id, user_id, source_type, source_id, title, description, content_format, content, snapshot_json, created_at, updated_at, deleted
            FROM user_collection
            WHERE user_id = #{userId} AND deleted = 0
            ORDER BY created_at DESC
            """)
    List<UserCollectionEntity> findByUserId(@Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, source_type, source_id, title, description, content_format, content, snapshot_json, created_at, updated_at, deleted
            FROM user_collection
            WHERE id = #{id} AND user_id = #{userId} AND deleted = 0
            LIMIT 1
            """)
    UserCollectionEntity selectByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Select("""
            SELECT id, user_id, source_type, source_id, title, description, content_format, content, snapshot_json, created_at, updated_at, deleted
            FROM user_collection
            WHERE user_id = #{userId} AND source_type = #{sourceType} AND source_id = #{sourceId} AND deleted = 0
            LIMIT 1
            """)
    UserCollectionEntity selectByUserAndSource(@Param("userId") Long userId,
                                               @Param("sourceType") String sourceType,
                                               @Param("sourceId") Long sourceId);

    @Select("""
            SELECT COUNT(*)
            FROM user_collection
            WHERE user_id = #{userId} AND deleted = 0
            """)
    long countByUserId(@Param("userId") Long userId);
}
