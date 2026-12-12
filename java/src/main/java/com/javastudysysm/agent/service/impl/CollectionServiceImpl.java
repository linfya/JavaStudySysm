package com.javastudysysm.agent.service.impl;

import com.javastudysysm.agent.dto.study.CollectionCreateRequest;
import com.javastudysysm.agent.dto.study.CollectionDetailResponse;
import com.javastudysysm.agent.dto.study.CollectionSummaryResponse;
import com.javastudysysm.agent.entity.UserCollectionEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.UserCollectionMapper;
import com.javastudysysm.agent.service.CollectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CollectionServiceImpl implements CollectionService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final UserCollectionMapper userCollectionMapper;

    @Override
    public List<CollectionSummaryResponse> listCollections(Long userId) {
        return userCollectionMapper.findByUserId(userId).stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public CollectionDetailResponse getCollectionDetail(Long userId, Long collectionId) {
        return toDetail(requireCollection(userId, collectionId));
    }

    @Override
    @Transactional
    public CollectionDetailResponse createCollection(Long userId, CollectionCreateRequest request) {
        String sourceType = normalizeRequiredText(request.getSourceType(), "收藏来源不能为空");
        if (request.getSourceId() != null) {
            UserCollectionEntity existing = userCollectionMapper.selectByUserAndSource(userId, sourceType, request.getSourceId());
            if (existing != null) {
                return toDetail(existing);
            }
        }

        UserCollectionEntity entity = new UserCollectionEntity();
        entity.setUserId(userId);
        entity.setSourceType(sourceType);
        entity.setSourceId(request.getSourceId());
        entity.setTitle(resolveTitle(request));
        entity.setDescription(resolveDescription(request));
        entity.setContentFormat(resolveContentFormat(request.getContentFormat()));
        entity.setContent(resolveContent(request));
        entity.setSnapshotJson(buildSnapshotJson(request.getLanguage()));
        entity.setDeleted(false);
        if (userCollectionMapper.insert(entity) != 1 || entity.getId() == null) {
            throw new BusinessException("创建收藏失败");
        }
        return toDetail(entity);
    }

    @Override
    @Transactional
    public void deleteCollection(Long userId, Long collectionId) {
        UserCollectionEntity entity = requireCollection(userId, collectionId);
        if (userCollectionMapper.deleteById(entity.getId()) != 1) {
            throw new BusinessException("删除收藏失败");
        }
    }

    private UserCollectionEntity requireCollection(Long userId, Long collectionId) {
        UserCollectionEntity entity = userCollectionMapper.selectByIdAndUserId(collectionId, userId);
        if (entity == null) {
            throw new BusinessException("收藏内容不存在");
        }
        return entity;
    }

    private CollectionSummaryResponse toSummary(UserCollectionEntity entity) {
        return CollectionSummaryResponse.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .typeLabel(resolveTypeLabel(entity.getSourceType()))
                .language(resolveLanguage(entity))
                .date(formatDate(entity.getCreatedAt()))
                .description(entity.getDescription())
                .build();
    }

    private CollectionDetailResponse toDetail(UserCollectionEntity entity) {
        return CollectionDetailResponse.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .typeLabel(resolveTypeLabel(entity.getSourceType()))
                .language(resolveLanguage(entity))
                .date(formatDate(entity.getCreatedAt()))
                .description(entity.getDescription())
                .content(entity.getContent())
                .contentFormat(entity.getContentFormat())
                .build();
    }

    private String resolveTitle(CollectionCreateRequest request) {
        if (StringUtils.hasText(request.getTitle())) {
            return request.getTitle().trim();
        }
        String content = request.getContent();
        if (StringUtils.hasText(content)) {
            String compact = content.replaceAll("\\s+", " ").trim();
            return compact.length() > 24 ? compact.substring(0, 24) + "..." : compact;
        }
        return "未命名收藏";
    }

    private String resolveDescription(CollectionCreateRequest request) {
        if (StringUtils.hasText(request.getDescription())) {
            return request.getDescription().trim();
        }
        return resolveTypeLabel(request.getSourceType()) + "收藏内容";
    }

    private String resolveContent(CollectionCreateRequest request) {
        return normalizeRequiredText(request.getContent(), "收藏内容不能为空");
    }

    private String resolveContentFormat(String contentFormat) {
        if (!StringUtils.hasText(contentFormat)) {
            return "markdown";
        }
        String normalized = contentFormat.trim().toLowerCase();
        if (!List.of("code", "markdown", "text").contains(normalized)) {
            return "markdown";
        }
        return normalized;
    }

    private String resolveTypeLabel(String sourceType) {
        return switch (sourceType) {
            case "KNOWLEDGE_TOPIC" -> "知识点";
            case "CHAT_MESSAGE" -> "AI 对话";
            case "EXERCISE_REFERENCE", "EXERCISE" -> "练习题";
            default -> "收藏";
        };
    }

    private String resolveLanguage(UserCollectionEntity entity) {
        if ("code".equals(entity.getContentFormat())) {
            return "Java";
        }
        return null;
    }

    private String buildSnapshotJson(String language) {
        if (!StringUtils.hasText(language)) {
            return null;
        }
        return "{\"language\":\"" + language.trim().replace("\"", "") + "\"}";
    }

    private String formatDate(LocalDateTime time) {
        return time == null ? "" : DATE_FORMATTER.format(time);
    }

    private String normalizeRequiredText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(message);
        }
        return value.trim();
    }
}
