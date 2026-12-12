package com.javastudysysm.agent.dto.study;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CollectionDetailResponse {

    private Long id;
    private String title;
    private String typeLabel;
    private String language;
    private String date;
    private String description;
    private String content;
    private String contentFormat;
}
