package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.StudyPlanDetailResponse;
import com.javastudysysm.agent.dto.study.StudyPlanGenerateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanPhaseProgressUpdateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanSummaryResponse;
import com.javastudysysm.agent.dto.study.StudyPlanTaskStatusUpdateRequest;

import java.util.List;

public interface StudyPlanService {

    List<StudyPlanSummaryResponse> listPlans(Long userId);

    StudyPlanDetailResponse getCurrentPlan(Long userId);

    StudyPlanDetailResponse generatePlan(Long userId, StudyPlanGenerateRequest request);

    StudyPlanDetailResponse getPlanDetail(Long userId, Long planId);

    void deletePlan(Long userId, Long planId);

    StudyPlanDetailResponse updateCurrentPhase(Long userId, Long planId, StudyPlanPhaseProgressUpdateRequest request);

    StudyPlanDetailResponse updateTaskStatus(Long userId, Long planId, Long taskId, StudyPlanTaskStatusUpdateRequest request);
}
