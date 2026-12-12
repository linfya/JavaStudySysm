package com.javastudysysm.agent.dto.agent;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class AgentRunDetailResponse {

    private AgentRunSummaryResponse run;
    private List<AgentStepResponse> steps;
}
