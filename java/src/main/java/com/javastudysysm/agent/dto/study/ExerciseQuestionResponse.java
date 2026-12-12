package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ExerciseQuestionResponse {

    private Long id;
    private String type;
    private String difficultyLabel;
    private String title;
    private String contentMarkdown;
    private String categoryCode;
    private String difficultyCode;
    private String starterCode;
    private String language;
    private String hint;
}
