package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.ExerciseEvaluationResponse;
import com.javastudysysm.agent.dto.study.ExerciseMetaResponse;
import com.javastudysysm.agent.dto.study.ExerciseQuestionResponse;
import com.javastudysysm.agent.dto.study.ExerciseSubmitRequest;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.ExerciseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exercises")
@RequiredArgsConstructor
public class ExerciseController {

    private final ExerciseService exerciseService;
    private final AuthService authService;

    @GetMapping("/meta")
    public ApiResponse<ExerciseMetaResponse> getMeta() {
        return ApiResponse.success(exerciseService.getExerciseMeta());
    }

    @GetMapping("/next")
    public ApiResponse<ExerciseQuestionResponse> getNextExercise(@RequestParam(required = false) String categoryCode,
                                                                 @RequestParam(required = false) String difficultyCode) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(exerciseService.getNextExercise(userId, categoryCode, difficultyCode));
    }

    @PostMapping("/{exerciseId}/submissions")
    public ApiResponse<ExerciseEvaluationResponse> submitExercise(@PathVariable Long exerciseId,
                                                                  @Valid @RequestBody ExerciseSubmitRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(exerciseService.submitExercise(userId, exerciseId, request));
    }
}
