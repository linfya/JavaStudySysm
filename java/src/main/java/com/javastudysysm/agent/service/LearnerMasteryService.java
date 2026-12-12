package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.agent.LearnerProfileResponse;
import com.javastudysysm.agent.entity.KnowledgePointEntity;
import com.javastudysysm.agent.entity.LearnerMasteryEntity;
import com.javastudysysm.agent.mapper.KnowledgePointMapper;
import com.javastudysysm.agent.mapper.LearnerMasteryMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 学习者知识点掌握度画像与遗忘曲线复习调度服务。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LearnerMasteryService {

    private static final double INITIAL_MASTERY = 0.30;
    private static final double MIN_MASTERY = 0.05;
    private static final double MAX_MASTERY = 0.99;

    private final KnowledgePointMapper knowledgePointMapper;
    private final LearnerMasteryMapper learnerMasteryMapper;

    public LearnerProfileResponse getLearnerProfile(Long userId) {
        List<KnowledgePointEntity> points;
        List<LearnerMasteryEntity> masteryRows;
        try {
            points = knowledgePointMapper.findAllOrdered();
            masteryRows = learnerMasteryMapper.findByUserId(userId);
        } catch (Exception ex) {
            log.warn("读取学习者画像失败（请确认已执行 migrate_rag_and_mastery.sql）：{}", ex.getMessage());
            return LearnerProfileResponse.builder()
                    .overallMasteryPercent(0)
                    .totalPoints(0)
                    .practicedPoints(0)
                    .masteredPoints(0)
                    .dueReviewCount(0)
                    .items(List.of())
                    .recommendations(List.of())
                    .build();
        }

        Map<Long, LearnerMasteryEntity> masteryByPointId = new LinkedHashMap<>();
        for (LearnerMasteryEntity row : masteryRows) {
            masteryByPointId.put(row.getKnowledgePointId(), row);
        }

        LocalDateTime now = LocalDateTime.now();
        List<LearnerProfileResponse.KnowledgeMasteryItem> items = new ArrayList<>();
        int practiced = 0;
        int mastered = 0;
        int dueCount = 0;
        double masterySum = 0.0;

        for (KnowledgePointEntity point : points) {
            LearnerMasteryEntity record = masteryByPointId.get(point.getId());
            double score = record != null && record.getMastery() != null
                    ? record.getMastery().doubleValue()
                    : INITIAL_MASTERY;
            int percent = (int) Math.round(score * 100);
            int evidence = record != null && record.getEvidenceCount() != null ? record.getEvidenceCount() : 0;
            boolean due = record != null && record.getNextReviewAt() != null && !record.getNextReviewAt().isAfter(now);

            if (evidence > 0) {
                practiced++;
                masterySum += score;
            }
            if (percent >= 75) {
                mastered++;
            }
            if (due) {
                dueCount++;
            }

            items.add(LearnerProfileResponse.KnowledgeMasteryItem.builder()
                    .pointId(point.getId())
                    .code(point.getCode())
                    .name(point.getName())
                    .categoryCode(point.getCategoryCode())
                    .description(point.getDescription())
                    .masteryPercent(percent)
                    .masteryScore(score)
                    .evidenceCount(evidence)
                    .correctCount(record != null && record.getCorrectCount() != null ? record.getCorrectCount() : 0)
                    .wrongCount(record != null && record.getWrongCount() != null ? record.getWrongCount() : 0)
                    .lastEvidenceSummary(record != null ? record.getLastEvidenceSummary() : null)
                    .lastPracticedAt(record != null ? record.getLastPracticedAt() : null)
                    .nextReviewAt(record != null ? record.getNextReviewAt() : null)
                    .dueForReview(due)
                    .build());
        }

        int overallPercent = practiced > 0
                ? (int) Math.round((masterySum / practiced) * 100)
                : (points.isEmpty() ? 0 : (int) Math.round(INITIAL_MASTERY * 100));

        List<LearnerProfileResponse.ReviewRecommendation> recommendations = buildRecommendations(items);

        return LearnerProfileResponse.builder()
                .overallMasteryPercent(overallPercent)
                .totalPoints(points.size())
                .practicedPoints(practiced)
                .masteredPoints(mastered)
                .dueReviewCount(dueCount)
                .items(items)
                .recommendations(recommendations)
                .build();
    }

    /**
     * 应用一次知识点掌握度观测（可来自 Profiler Agent 异步评估或练习题即时批改）。
     */
    public void applyObservation(Long userId, String knowledgeCode, double delta, boolean positive, String summary) {
        if (userId == null || !StringUtils.hasText(knowledgeCode)) {
            return;
        }
        try {
            KnowledgePointEntity point = knowledgePointMapper.selectByCode(knowledgeCode.trim());
            if (point == null) {
                return;
            }
            LearnerMasteryEntity existing = learnerMasteryMapper.selectByUserAndPoint(userId, point.getId());
            LocalDateTime now = LocalDateTime.now();

            double current = existing != null && existing.getMastery() != null
                    ? existing.getMastery().doubleValue()
                    : INITIAL_MASTERY;
            double boundedDelta = Math.max(-0.20, Math.min(0.20, delta));
            double nextMastery = Math.max(MIN_MASTERY, Math.min(MAX_MASTERY, current + boundedDelta));
            LocalDateTime nextReviewAt = computeNextReviewAt(now, nextMastery, positive);

            if (existing == null) {
                LearnerMasteryEntity entity = new LearnerMasteryEntity();
                entity.setUserId(userId);
                entity.setKnowledgePointId(point.getId());
                entity.setMastery(toDecimal(nextMastery));
                entity.setEvidenceCount(1);
                entity.setCorrectCount(positive ? 1 : 0);
                entity.setWrongCount(positive ? 0 : 1);
                entity.setLastEvidenceSummary(abbreviate(summary, 280));
                entity.setLastPracticedAt(now);
                entity.setNextReviewAt(nextReviewAt);
                learnerMasteryMapper.insert(entity);
            } else {
                existing.setMastery(toDecimal(nextMastery));
                existing.setEvidenceCount((existing.getEvidenceCount() == null ? 0 : existing.getEvidenceCount()) + 1);
                existing.setCorrectCount((existing.getCorrectCount() == null ? 0 : existing.getCorrectCount()) + (positive ? 1 : 0));
                existing.setWrongCount((existing.getWrongCount() == null ? 0 : existing.getWrongCount()) + (positive ? 0 : 1));
                existing.setLastEvidenceSummary(abbreviate(summary, 280));
                existing.setLastPracticedAt(now);
                existing.setNextReviewAt(nextReviewAt);
                learnerMasteryMapper.updateById(existing);
            }
        } catch (Exception ex) {
            log.warn("更新知识点掌握度失败，userId={}, code={}：{}", userId, knowledgeCode, ex.getMessage());
        }
    }

    /**
     * 练习题提交后即时更新对应知识点掌握度。
     */
    public void recordExerciseOutcome(Long userId, String categoryCode, String questionTitle, int score, boolean correct) {
        String pointCode = mapExerciseCategoryToKnowledgeCode(categoryCode);
        double delta;
        if (correct) {
            delta = score >= 90 ? 0.14 : 0.09;
        } else {
            delta = score < 50 ? -0.10 : -0.05;
        }
        String summary = (correct ? "练习通过" : "练习薄弱") + "（" + score + "分）：" + (questionTitle == null ? "" : questionTitle);
        applyObservation(userId, pointCode, delta, correct, summary);
    }

    /**
     * 供 Agent 工具调用：返回简洁文本版学习者薄弱知识点画像。
     */
    public String buildProfileTextForAgent(Long userId, int limit) {
        LearnerProfileResponse profile = getLearnerProfile(userId);
        if (profile.getItems().isEmpty()) {
            return "当前暂无知识点画像记录。";
        }
        int safeLimit = Math.max(1, Math.min(limit, 8));
        List<LearnerProfileResponse.KnowledgeMasteryItem> weakest = profile.getItems().stream()
                .sorted(Comparator
                        .comparing(LearnerProfileResponse.KnowledgeMasteryItem::isDueForReview).reversed()
                        .thenComparingInt(LearnerProfileResponse.KnowledgeMasteryItem::getMasteryPercent))
                .limit(safeLimit)
                .toList();

        StringBuilder sb = new StringBuilder();
        sb.append(String.format("综合掌握度：%d%%（已评估 %d/%d 个知识点，待复习 %d 个）\n薄弱与优先复习知识点：\n",
                profile.getOverallMasteryPercent(), profile.getPracticedPoints(), profile.getTotalPoints(), profile.getDueReviewCount()));
        for (LearnerProfileResponse.KnowledgeMasteryItem item : weakest) {
            sb.append(String.format("- %s（%s）：掌握度 %d%%，交互 %d 次%s%s\n",
                    item.getName(),
                    item.getCode(),
                    item.getMasteryPercent(),
                    item.getEvidenceCount(),
                    item.isDueForReview() ? "【已到复习周期】" : "",
                    StringUtils.hasText(item.getLastEvidenceSummary()) ? "，近期记录：" + item.getLastEvidenceSummary() : ""));
        }
        return sb.toString();
    }

    /**
     * 基于简化艾宾浩斯遗忘曲线计算下次复习时间。
     */
    LocalDateTime computeNextReviewAt(LocalDateTime now, double mastery, boolean positive) {
        if (!positive || mastery < 0.40) {
            return now.plusDays(1);
        }
        if (mastery < 0.65) {
            return now.plusDays(3);
        }
        if (mastery < 0.85) {
            return now.plusDays(7);
        }
        return now.plusDays(14);
    }

    private String mapExerciseCategoryToKnowledgeCode(String categoryCode) {
        if (!StringUtils.hasText(categoryCode)) {
            return "java-syntax";
        }
        return switch (categoryCode.trim().toLowerCase()) {
            case "syntax", "basic", "java-syntax" -> "java-syntax";
            case "oop" -> "oop";
            case "collections", "collection" -> "collections";
            case "generics", "reflect", "reflection", "annotation" -> "generics-reflect";
            case "io", "exception", "exception-io" -> "exception-io";
            case "lambda", "stream", "functional" -> "lambda-stream";
            case "concurrency", "thread", "multithreading" -> "concurrency";
            case "jvm" -> "jvm";
            case "mysql", "jdbc", "sql", "database" -> "mysql-jdbc";
            case "spring", "springboot", "spring-boot" -> "spring-boot";
            case "mybatis" -> "mybatis";
            case "redis", "cache", "middleware" -> "redis-cache";
            default -> "java-syntax";
        };
    }

    private List<LearnerProfileResponse.ReviewRecommendation> buildRecommendations(
            List<LearnerProfileResponse.KnowledgeMasteryItem> items) {
        return items.stream()
                .sorted(Comparator
                        .comparing(LearnerProfileResponse.KnowledgeMasteryItem::isDueForReview).reversed()
                        .thenComparingInt(LearnerProfileResponse.KnowledgeMasteryItem::getMasteryPercent))
                .limit(4)
                .map(item -> {
                    String reason;
                    String action;
                    if (item.isDueForReview()) {
                        reason = "已到达遗忘曲线复习节点，建议巩固防遗忘";
                        action = "在 AI 对话中发起针对「" + item.getName() + "」的自测题";
                    } else if (item.getEvidenceCount() == 0) {
                        reason = "尚未建立练习与对话记录，掌握度处于基线";
                        action = "先学习知识库对应章节，再完成 1 道基础练习";
                    } else if (item.getMasteryPercent() < 60) {
                        reason = "近期交互显示该维度存在薄弱环节（掌握度 " + item.getMasteryPercent() + "%）";
                        action = "复盘错题并让 Tutor 梳理核心边界条件";
                    } else {
                        reason = "掌握度稳步提升中（" + item.getMasteryPercent() + "%），适合进阶挑战";
                        action = "尝试中等/困难编程题或源码原理追问";
                    }
                    return LearnerProfileResponse.ReviewRecommendation.builder()
                            .code(item.getCode())
                            .name(item.getName())
                            .masteryPercent(item.getMasteryPercent())
                            .reason(reason)
                            .suggestedAction(action)
                            .build();
                })
                .toList();
    }

    private BigDecimal toDecimal(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP);
    }

    private String abbreviate(String text, int limit) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String trimmed = text.replace("\r", " ").replace("\n", " ").trim();
        return trimmed.length() <= limit ? trimmed : trimmed.substring(0, limit) + "...";
    }
}
