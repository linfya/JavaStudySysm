package com.javastudysysm.agent.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@TableName("learner_mastery")
public class LearnerMasteryEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long knowledgePointId;

    private BigDecimal mastery;

    private Integer evidenceCount;

    private Integer correctCount;

    private Integer wrongCount;

    private String lastEvidenceSummary;

    private LocalDateTime lastPracticedAt;

    private LocalDateTime nextReviewAt;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;
}
