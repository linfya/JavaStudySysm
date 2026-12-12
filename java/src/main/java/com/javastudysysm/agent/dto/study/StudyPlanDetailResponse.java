package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class StudyPlanDetailResponse {

    private Long id;
    private String title;
    private String summary;
    private Integer estimatedWeeks;
    private String dailyHoursLabel;
    private String baseLevel;
    private String goal;
    private LocalDateTime generatedAt;
    private String status;
    private Integer currentPhaseNo;
    private String runId;
    private List<StudyPlanPhaseResponse> phases;
}
