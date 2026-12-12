package com.javastudysysm.agent.dto.study;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class CollectionCreateRequest {

    @NotBlank(message = "收藏来源不能为空")
    private String sourceType;

    private Long sourceId;

    private String title;

    private String description;

    private String content;

    private String contentFormat;

    private String language;
}
