package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StudyPlanGenerateRequest {

    @NotBlank(message = "当前基础不能为空")
    @Size(max = 32, message = "当前基础长度不能超过32个字符")
    private String baseLevel;

    @NotBlank(message = "学习目标不能为空")
    @Size(max = 500, message = "学习目标长度不能超过500个字符")
    private String goal;

    @NotBlank(message = "每日学习时长不能为空")
    private String dailyHours;
}
