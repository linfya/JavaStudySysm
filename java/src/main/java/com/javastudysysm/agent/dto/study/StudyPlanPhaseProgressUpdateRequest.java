package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StudyPlanPhaseProgressUpdateRequest {

    @NotNull(message = "当前阶段不能为空")
    @Min(value = 1, message = "当前阶段必须大于等于1")
    private Integer currentPhaseNo;
}
