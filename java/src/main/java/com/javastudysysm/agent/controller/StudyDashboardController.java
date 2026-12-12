package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.DashboardResponse;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.StudyDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/study")
@RequiredArgsConstructor
public class StudyDashboardController {

    private final StudyDashboardService studyDashboardService;
    private final AuthService authService;

    @GetMapping("/dashboard")
    public ApiResponse<DashboardResponse> getDashboard() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(studyDashboardService.getDashboard(userId));
    }
}
