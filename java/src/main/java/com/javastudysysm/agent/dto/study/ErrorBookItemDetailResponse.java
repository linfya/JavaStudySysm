package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ErrorBookItemDetailResponse {

    private Long id;
    private String title;
    private String questionType;
    private boolean mastered;
    private String createdAt;
    private String questionContent;
    private String wrongAnswer;
    private String analysisMarkdown;
}
