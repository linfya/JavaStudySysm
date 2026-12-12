package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class StudyPlanSummaryResponse {

    private Long id;
    private String title;
    private String summary;
    private Integer estimatedWeeks;
    private String dailyHoursLabel;
    private String status;
    private LocalDateTime generatedAt;
}
