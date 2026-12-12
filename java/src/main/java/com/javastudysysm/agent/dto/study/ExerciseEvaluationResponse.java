package com.javastudysysm.agent.dto.study;

import com.javastudysysm.agent.ai.sandbox.SandboxRunResult;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ExerciseEvaluationResponse {

    private Long submissionId;
    private String runId;
    private boolean correct;
    private Integer score;
    private String summary;
    private String feedbackMarkdown;
    private String referenceAnswerMarkdown;
    private Boolean addedToErrorBook;
    private Long errorBookItemId;
    private SandboxRunResult sandboxResult;
}
