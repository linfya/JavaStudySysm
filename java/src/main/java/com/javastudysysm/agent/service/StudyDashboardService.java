package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.DashboardResponse;

public interface StudyDashboardService {

    DashboardResponse getDashboard(Long userId);
}
