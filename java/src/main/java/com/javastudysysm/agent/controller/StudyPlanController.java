package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.StudyPlanDetailResponse;
import com.javastudysysm.agent.dto.study.StudyPlanGenerateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanPhaseProgressUpdateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanSummaryResponse;
import com.javastudysysm.agent.dto.study.StudyPlanTaskStatusUpdateRequest;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.StudyPlanService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RequiredArgsConstructor
@RequestMapping("/api/v1/study/plans")
@RestController
public class StudyPlanController {

    private final StudyPlanService studyPlanService;
    private final AuthService authService;

    @GetMapping
    public ApiResponse<List<StudyPlanSummaryResponse>> listPlans() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.listPlans(userId));
    }

    @GetMapping("/current")
    public ApiResponse<StudyPlanDetailResponse> getCurrentPlan() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.getCurrentPlan(userId));
    }

    @PostMapping("/generate")
    public ApiResponse<StudyPlanDetailResponse> generatePlan(@Valid @RequestBody StudyPlanGenerateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.generatePlan(userId, request));
    }

    @GetMapping("/{planId}")
    public ApiResponse<StudyPlanDetailResponse> getPlanDetail(@PathVariable Long planId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.getPlanDetail(userId, planId));
    }

    @DeleteMapping("/{planId}")
    public ApiResponse<Void> deletePlan(@PathVariable Long planId) {
        Long userId = authService.getCurrentSession().getUserId();
        studyPlanService.deletePlan(userId, planId);
        return ApiResponse.success(null);
    }

    @PatchMapping("/{planId}/phase")
    public ApiResponse<StudyPlanDetailResponse> updateCurrentPhase(@PathVariable Long planId,
                                                                   @Valid @RequestBody StudyPlanPhaseProgressUpdateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.updateCurrentPhase(userId, planId, request));
    }

    @PatchMapping("/{planId}/tasks/{taskId}")
    public ApiResponse<StudyPlanDetailResponse> updateTaskStatus(@PathVariable Long planId,
                                                                 @PathVariable Long taskId,
                                                                 @Valid @RequestBody StudyPlanTaskStatusUpdateRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyPlanService.updateTaskStatus(userId, planId, taskId, request));
    }
}
