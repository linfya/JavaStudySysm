package com.javastudysysm.agent.dto.chat;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChatStreamRequest {

    private Long conversationId;

    private String clientId;

    @NotBlank(message = "message 不能为空")
    private String message;

    private String skillCode;

    private String studyPlanContext;

    private String errorBookContext;
}
