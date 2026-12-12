package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ConversationDetailResponse {

    private Long id;
    private String title;
    private String skillCode;
    private List<MessageResponse> messages;
}