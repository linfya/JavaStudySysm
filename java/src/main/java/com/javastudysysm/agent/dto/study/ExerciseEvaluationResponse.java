package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ExerciseEvaluationResponse {

    private Long submissionId;
    private boolean correct;
    private Integer score;
    private String summary;
    private String feedbackMarkdown;
    private String referenceAnswerMarkdown;
    private Boolean addedToErrorBook;
    private Long errorBookItemId;
}
