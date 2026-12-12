package com.javastudysysm.agent.dto.study;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardResponse {

    private List<DashboardStatResponse> stats;
    private List<DashboardModuleResponse> modules;
    private List<DashboardRecentActivityResponse> recentActivities;
}
