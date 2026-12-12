package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.study.KnowledgeCategoryResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicDetailResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicSummaryResponse;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeService knowledgeService;
    private final AuthService authService;

    @GetMapping("/categories")
    public ApiResponse<List<KnowledgeCategoryResponse>> listCategories() {
        return ApiResponse.success(knowledgeService.listCategories());
    }

    @GetMapping("/topics")
    public ApiResponse<List<KnowledgeTopicSummaryResponse>> listTopics(@RequestParam(required = false) String categoryCode) {
        return ApiResponse.success(knowledgeService.listTopics(categoryCode));
    }

    @GetMapping("/topics/{topicId}")
    public ApiResponse<KnowledgeTopicDetailResponse> getTopicDetail(@PathVariable Long topicId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(knowledgeService.getTopicDetail(userId, topicId));
    }
}
