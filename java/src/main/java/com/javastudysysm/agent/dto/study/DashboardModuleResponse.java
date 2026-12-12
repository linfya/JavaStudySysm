package com.javastudysysm.agent.dto.study;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardModuleResponse {

    private String code;
    private String title;
    private String description;
    private String path;
    private String iconKey;
}
