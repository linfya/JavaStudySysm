package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ErrorBookItemResponse {

    private Long id;
    private String title;
    private String date;
    private boolean mastered;
    private String questionType;
}
