package com.javastudysysm.agent.service.impl;

import com.javastudysysm.agent.dto.study.DashboardModuleResponse;
import com.javastudysysm.agent.dto.study.DashboardRecentActivityResponse;
import com.javastudysysm.agent.dto.study.DashboardResponse;
import com.javastudysysm.agent.dto.study.DashboardStatResponse;
import com.javastudysysm.agent.entity.ChatMessageEntity;
import com.javastudysysm.agent.entity.ExerciseSubmissionEntity;
import com.javastudysysm.agent.entity.StudyPlanEntity;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseSubmissionMapper;
import com.javastudysysm.agent.mapper.KnowledgeTopicMapper;
import com.javastudysysm.agent.mapper.NewChatMapper;
import com.javastudysysm.agent.mapper.StudyPlanMapper;
import com.javastudysysm.agent.mapper.StudyPlanTaskMapper;
import com.javastudysysm.agent.mapper.UserCollectionMapper;
import com.javastudysysm.agent.service.StudyDashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StudyDashboardServiceImpl implements StudyDashboardService {

    private final StudyPlanMapper studyPlanMapper;
    private final StudyPlanTaskMapper studyPlanTaskMapper;
    private final ExerciseSubmissionMapper exerciseSubmissionMapper;
    private final ErrorBookItemMapper errorBookItemMapper;
    private final KnowledgeTopicMapper knowledgeTopicMapper;
    private final UserCollectionMapper userCollectionMapper;
    private final NewChatMapper newChatMapper;

    @Override
    public DashboardResponse getDashboard(Long userId) {
        long totalTasks = studyPlanTaskMapper.countByUserId(userId);
        long completedTasks = studyPlanTaskMapper.countCompletedByUserId(userId);
        long totalSubmissions = exerciseSubmissionMapper.countByUserId(userId);
        long correctSubmissions = exerciseSubmissionMapper.countCorrectByUserId(userId);
        long unmasteredErrors = errorBookItemMapper.countUnmasteredByUserId(userId);
        long collections = userCollectionMapper.countByUserId(userId);
        long knowledgeTopics = knowledgeTopicMapper.countAvailableTopics();

        return DashboardResponse.builder()
                .stats(List.of(
                        DashboardStatResponse.builder()
                                .code("plan-progress")
                                .label("计划进度")
                                .value(formatPercent(completedTasks, totalTasks))
                                .trend(completedTasks + "/" + totalTasks)
                                .iconKey("target")
                                .build(),
                        DashboardStatResponse.builder()
                                .code("exercise-accuracy")
                                .label("练习正确率")
                                .value(formatPercent(correctSubmissions, totalSubmissions))
                                .trend(totalSubmissions + " 次提交")
                                .iconKey("flame")
                                .build(),
                        DashboardStatResponse.builder()
                                .code("knowledge-count")
                                .label("知识点")
                                .value(String.valueOf(knowledgeTopics))
                                .trend("可学习")
                                .iconKey("book")
                                .build(),
                        DashboardStatResponse.builder()
                                .code("review-count")
                                .label("待复盘")
                                .value(String.valueOf(unmasteredErrors))
                                .trend(collections + " 条收藏")
                                .iconKey("clock")
                                .build()
                ))
                .modules(buildModules(userId, unmasteredErrors))
                .recentActivities(buildRecentActivities(userId))
                .build();
    }

    private List<DashboardModuleResponse> buildModules(Long userId, long unmasteredErrors) {
        StudyPlanEntity currentPlan = studyPlanMapper.selectCurrentActiveByUserId(userId);
        return List.of(
                DashboardModuleResponse.builder()
                        .code("study-plan")
                        .title("学习计划")
                        .description(currentPlan == null ? "制定阶段目标与每周安排，生成专属 Java 学习路径。" : "继续推进当前计划：" + currentPlan.getTitle())
                        .path("/study/plan")
                        .iconKey("calendar")
                        .build(),
                DashboardModuleResponse.builder()
                        .code("knowledge-base")
                        .title("知识点库")
                        .description("按主题查看 Java 知识体系，支持收藏重点内容。")
                        .path("/study/knowledge")
                        .iconKey("library")
                        .build(),
                DashboardModuleResponse.builder()
                        .code("exercise-center")
                        .title("练习题")
                        .description("按分类和难度练习，提交后由 AI 批改并生成解析。")
                        .path("/study/exercise")
                        .iconKey("exercise")
                        .build(),
                DashboardModuleResponse.builder()
                        .code("error-book")
                        .title("错题本")
                        .description(unmasteredErrors > 0 ? "还有 " + unmasteredErrors + " 道错题待复盘。" : "查看历史错题与复盘记录。")
                        .path("/user/errorbook")
                        .iconKey("errorbook")
                        .build()
        );
    }

    private List<DashboardRecentActivityResponse> buildRecentActivities(Long userId) {
        List<ActivityItem> activities = new ArrayList<>();
        for (ExerciseSubmissionEntity submission : exerciseSubmissionMapper.findRecentByUserId(userId, 3)) {
            activities.add(new ActivityItem(
                    submission.getId(),
                    "完成一次练习提交" + (submission.getScore() == null ? "" : "，得分 " + submission.getScore()),
                    "/study/exercise",
                    submission.getSubmittedAt() == null ? submission.getCreatedAt() : submission.getSubmittedAt()
            ));
        }
        for (ChatMessageEntity message : newChatMapper.findRecentByUserId(userId, 3)) {
            if (!"user".equals(message.getRole())) {
                continue;
            }
            activities.add(new ActivityItem(
                    message.getId(),
                    "发起 AI 学习对话：" + preview(message.getContent()),
                    "/chat",
                    message.getCreatedAt()
            ));
        }
        return activities.stream()
                .filter(item -> item.occurredAt() != null)
                .sorted(Comparator.comparing(ActivityItem::occurredAt).reversed())
                .limit(5)
                .map(item -> DashboardRecentActivityResponse.builder()
                        .id(item.id())
                        .title(item.title())
                        .targetPath(item.targetPath())
                        .relativeTime(formatRelativeTime(item.occurredAt()))
                        .build())
                .toList();
    }

    private String formatPercent(long numerator, long denominator) {
        if (denominator <= 0) {
            return "0%";
        }
        return Math.round(numerator * 100.0 / denominator) + "%";
    }

    private String preview(String content) {
        if (!StringUtils.hasText(content)) {
            return "新的问题";
        }
        String compact = content.replaceAll("\\s+", " ").trim();
        return compact.length() > 24 ? compact.substring(0, 24) + "..." : compact;
    }

    private String formatRelativeTime(LocalDateTime time) {
        Duration duration = Duration.between(time, LocalDateTime.now());
        if (duration.toMinutes() < 1) {
            return "刚刚";
        }
        if (duration.toHours() < 1) {
            return duration.toMinutes() + " 分钟前";
        }
        if (duration.toDays() < 1) {
            return duration.toHours() + " 小时前";
        }
        if (duration.toDays() < 30) {
            return duration.toDays() + " 天前";
        }
        return time.toLocalDate().toString();
    }

    private record ActivityItem(Long id, String title, String targetPath, LocalDateTime occurredAt) {
    }
}
