package com.javastudysysm.agent.dto.agent;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AgentStepResponse {

    private Long id;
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
    private LocalDateTime createdAt;
}
