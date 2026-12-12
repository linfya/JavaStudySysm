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
@TableName("agent_step")
public class AgentStepEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String runId;

    private Integer seqNo;

    private String agent;

    private String agentName;

    private String stepType;

    private String provider;

    private String model;

    private Boolean fallbackUsed;

    private String status;

    private String inputSummary;

    private String outputSummary;

    private String detailJson;

    private Integer promptTokens;

    private Integer completionTokens;

    private Integer totalTokens;

    private Long latencyMs;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
