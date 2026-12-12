package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ErrorBookItemCreateRequest {

    @NotNull(message = "练习题ID不能为空")
    private Long exerciseId;

    @NotNull(message = "提交记录ID不能为空")
    private Long submissionId;
}
