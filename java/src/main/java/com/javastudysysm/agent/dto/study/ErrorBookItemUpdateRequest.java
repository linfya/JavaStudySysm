package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ErrorBookItemUpdateRequest {

    @NotNull(message = "掌握状态不能为空")
    private Boolean mastered;
}
