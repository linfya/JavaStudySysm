package com.javastudysysm.agent.dto.study;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KnowledgeTopicDetailResponse {

    private Long id;
    private String title;
    private String description;
    private String categoryCode;
    private String categoryName;
    private String breadcrumbLabel;
    private String contentMarkdown;
    private Boolean collected;
    private Long collectionId;
}
