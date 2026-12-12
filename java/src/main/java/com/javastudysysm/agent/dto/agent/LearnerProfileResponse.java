package com.javastudysysm.agent.dto.agent;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 学习者知识点掌握度画像响应（用于前端雷达图、掌握分布与薄弱复习推荐）。
 */
@Data
@Builder
public class LearnerProfileResponse {

    private int overallMasteryPercent;
    private int totalPoints;
    private int practicedPoints;
    private int masteredPoints;
    private int dueReviewCount;
    private List<KnowledgeMasteryItem> items;
    private List<ReviewRecommendation> recommendations;

    @Data
    @Builder
    public static class KnowledgeMasteryItem {
        private Long pointId;
        private String code;
        private String name;
        private String categoryCode;
        private String description;
        private int masteryPercent;
        private double masteryScore;
        private int evidenceCount;
        private int correctCount;
        private int wrongCount;
        private String lastEvidenceSummary;
        private LocalDateTime lastPracticedAt;
        private LocalDateTime nextReviewAt;
        private boolean dueForReview;
    }

    @Data
    @Builder
    public static class ReviewRecommendation {
        private String code;
        private String name;
        private int masteryPercent;
        private String reason;
        private String suggestedAction;
    }
}
