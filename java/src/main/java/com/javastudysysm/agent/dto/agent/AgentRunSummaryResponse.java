package com.javastudysysm.agent.dto.agent;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AgentRunSummaryResponse {

    private String runId;
    private Long conversationId;
    private String workflow;
    private String status;
    private String inputSummary;
    private String outputSummary;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer totalTokens;
    private Long latencyMs;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;
}
