package com.javastudysysm.agent.dto.study;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ExerciseMetaResponse {

    private List<SelectOptionResponse> categories;
    private List<SelectOptionResponse> difficulties;
}
