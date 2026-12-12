package com.javastudysysm.agent.dto.study;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardRecentActivityResponse {

    private Long id;
    private String title;
    private String relativeTime;
    private String targetPath;
}
