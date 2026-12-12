package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class MessageResponse {

    private Long id;
    private String role;
    private String content;
    private String status;
    private String skillCode;
    private Integer seqNo;
    private LocalDateTime createdAt;
}