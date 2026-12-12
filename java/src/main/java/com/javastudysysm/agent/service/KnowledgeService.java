package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.study.KnowledgeCategoryResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicDetailResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicSummaryResponse;

import java.util.List;

public interface KnowledgeService {

    List<KnowledgeCategoryResponse> listCategories();

    List<KnowledgeTopicSummaryResponse> listTopics(String categoryCode);

    KnowledgeTopicDetailResponse getTopicDetail(Long userId, Long topicId);
}
