package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.ExerciseEvaluationResponse;
import com.javastudysysm.agent.dto.study.ExerciseMetaResponse;
import com.javastudysysm.agent.dto.study.ExerciseQuestionResponse;
import com.javastudysysm.agent.dto.study.ExerciseSubmitRequest;

public interface ExerciseService {

    ExerciseMetaResponse getExerciseMeta();

    ExerciseQuestionResponse getNextExercise(Long userId, String categoryCode, String difficultyCode);

    ExerciseEvaluationResponse submitExercise(Long userId, Long exerciseId, ExerciseSubmitRequest request);
}
