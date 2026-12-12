package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ConversationSummaryResponse {

    private Long id;
    private String title;
    private String skillCode;
    private String lastMessagePreview;
    private Integer messageCount;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;
}