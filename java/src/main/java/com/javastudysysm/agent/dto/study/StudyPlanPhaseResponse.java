package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class StudyPlanPhaseResponse {

    private Long id;
    private Integer phaseNo;
    private String weekLabel;
    private String title;
    private String description;
    private Boolean current;
    private Boolean completed;
    private List<StudyPlanTaskResponse> tasks;
}
