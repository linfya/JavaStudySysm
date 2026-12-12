package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ExerciseSubmitRequest {

    @NotBlank(message = "答案不能为空")
    private String answer;
}
