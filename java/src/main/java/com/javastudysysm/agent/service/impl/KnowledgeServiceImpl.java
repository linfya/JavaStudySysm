package com.javastudysysm.agent.service.impl;

import com.javastudysysm.agent.dto.study.KnowledgeCategoryResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicDetailResponse;
import com.javastudysysm.agent.dto.study.KnowledgeTopicSummaryResponse;
import com.javastudysysm.agent.entity.KnowledgeCategoryEntity;
import com.javastudysysm.agent.entity.KnowledgeTopicEntity;
import com.javastudysysm.agent.entity.UserCollectionEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.KnowledgeCategoryMapper;
import com.javastudysysm.agent.mapper.KnowledgeTopicMapper;
import com.javastudysysm.agent.mapper.UserCollectionMapper;
import com.javastudysysm.agent.service.KnowledgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class KnowledgeServiceImpl implements KnowledgeService {

    private static final String SOURCE_TYPE_KNOWLEDGE_TOPIC = "KNOWLEDGE_TOPIC";

    private final KnowledgeCategoryMapper knowledgeCategoryMapper;
    private final KnowledgeTopicMapper knowledgeTopicMapper;
    private final UserCollectionMapper userCollectionMapper;

    @Override
    public List<KnowledgeCategoryResponse> listCategories() {
        return knowledgeCategoryMapper.findAllEnabled().stream()
                .map(this::toCategoryResponse)
                .toList();
    }

    @Override
    public List<KnowledgeTopicSummaryResponse> listTopics(String categoryCode) {
        if (!StringUtils.hasText(categoryCode)) {
            return List.of();
        }
        return knowledgeTopicMapper.findByCategoryCode(categoryCode.trim()).stream()
                .map(this::toTopicSummaryResponse)
                .toList();
    }

    @Override
    @Transactional
    public KnowledgeTopicDetailResponse getTopicDetail(Long userId, Long topicId) {
        KnowledgeTopicEntity topic = knowledgeTopicMapper.selectAvailableById(topicId);
        if (topic == null) {
            throw new BusinessException("知识点不存在");
        }
        KnowledgeCategoryEntity category = knowledgeCategoryMapper.selectEnabledById(topic.getCategoryId());
        if (category == null) {
            throw new BusinessException("知识点分类不存在");
        }
        knowledgeTopicMapper.increaseViewCount(topicId);
        UserCollectionEntity collection = userCollectionMapper.selectByUserAndSource(userId, SOURCE_TYPE_KNOWLEDGE_TOPIC, topicId);
        return KnowledgeTopicDetailResponse.builder()
                .id(topic.getId())
                .title(topic.getTitle())
                .description(resolveDescription(topic))
                .categoryCode(category.getCode())
                .categoryName(category.getName())
                .breadcrumbLabel(category.getName() + " / " + topic.getTitle())
                .contentMarkdown(topic.getContentMarkdown())
                .collected(collection != null)
                .collectionId(collection == null ? null : collection.getId())
                .build();
    }

    private KnowledgeCategoryResponse toCategoryResponse(KnowledgeCategoryEntity category) {
        return KnowledgeCategoryResponse.builder()
                .id(category.getId())
                .code(category.getCode())
                .name(category.getName())
                .build();
    }

    private KnowledgeTopicSummaryResponse toTopicSummaryResponse(KnowledgeTopicEntity topic) {
        return KnowledgeTopicSummaryResponse.builder()
                .id(topic.getId())
                .title(topic.getTitle())
                .description(resolveDescription(topic))
                .build();
    }

    private String resolveDescription(KnowledgeTopicEntity topic) {
        if (StringUtils.hasText(topic.getSummary())) {
            return topic.getSummary().trim();
        }
        String content = topic.getContentMarkdown();
        if (!StringUtils.hasText(content)) {
            return "暂无摘要";
        }
        String compact = content.replaceAll("[#>`*_\\-]", " ").replaceAll("\\s+", " ").trim();
        return compact.length() > 80 ? compact.substring(0, 80) + "..." : compact;
    }
}
