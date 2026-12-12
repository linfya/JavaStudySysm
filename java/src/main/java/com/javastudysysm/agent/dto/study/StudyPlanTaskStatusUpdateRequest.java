package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StudyPlanTaskStatusUpdateRequest {

    @NotNull(message = "任务完成状态不能为空")
    private Boolean completed;
}
