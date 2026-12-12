package com.javastudysysm.agent.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@TableName("knowledge_chunk")
public class KnowledgeChunkEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long topicId;

    private Integer chunkNo;

    private String title;

    private String content;

    private String embeddingRef;

    private LocalDateTime indexedAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
