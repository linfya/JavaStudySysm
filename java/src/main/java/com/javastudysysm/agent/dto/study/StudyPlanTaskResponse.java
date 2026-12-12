package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class StudyPlanTaskResponse {

    private Long id;
    private Integer taskNo;
    private String content;
    private Boolean completed;
    private LocalDateTime completedAt;
}
