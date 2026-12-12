package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.dto.study.StudyPlanDetailResponse;
import com.javastudysysm.agent.dto.study.StudyPlanGenerateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanPhaseProgressUpdateRequest;
import com.javastudysysm.agent.dto.study.StudyPlanPhaseResponse;
import com.javastudysysm.agent.dto.study.StudyPlanSummaryResponse;
import com.javastudysysm.agent.dto.study.StudyPlanTaskResponse;
import com.javastudysysm.agent.dto.study.StudyPlanTaskStatusUpdateRequest;
import com.javastudysysm.agent.entity.StudyPlanEntity;
import com.javastudysysm.agent.entity.StudyPlanPhaseEntity;
import com.javastudysysm.agent.entity.StudyPlanTaskEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.StudyPlanMapper;
import com.javastudysysm.agent.mapper.StudyPlanPhaseMapper;
import com.javastudysysm.agent.mapper.StudyPlanTaskMapper;
import com.javastudysysm.agent.service.StudyPlanService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StudyPlanServiceImpl implements StudyPlanService {

    private static final String STATUS_ACTIVE = "ACTIVE";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_ARCHIVED = "ARCHIVED";

    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final TransactionTemplate transactionTemplate;
    private final StudyPlanMapper studyPlanMapper;
    private final StudyPlanPhaseMapper studyPlanPhaseMapper;
    private final StudyPlanTaskMapper studyPlanTaskMapper;

    @Override
    public List<StudyPlanSummaryResponse> listPlans(Long userId) {
        return studyPlanMapper.selectByUserIdOrderByStatusAndCreatedAtDesc(userId).stream()
                .map(this::toPlanSummaryResponse)
                .toList();
    }

    @Override
    public StudyPlanDetailResponse getCurrentPlan(Long userId) {
        StudyPlanEntity plan = studyPlanMapper.selectCurrentActiveByUserId(userId);
        return plan == null ? null : buildPlanDetail(plan);
    }

    @Override
    public StudyPlanDetailResponse generatePlan(Long userId, StudyPlanGenerateRequest request) {
        String baseLevel = normalizeRequiredText(request.getBaseLevel(), "当前基础不能为空");
        String goal = normalizeRequiredText(request.getGoal(), "学习目标不能为空");
        int dailyHours = resolveDailyHours(request.getDailyHours());
        // LLM 生成耗时较长，在事务外执行，避免长时间占用数据库连接
        AiStudyPlanResult aiPlan = generatePlanByAi(userId, baseLevel, goal, dailyHours);

        Long planId = transactionTemplate.execute(status -> persistGeneratedPlan(userId, baseLevel, goal, dailyHours, aiPlan));
        if (planId == null) {
            throw new BusinessException("生成学习计划失败");
        }
        return getPlanDetail(userId, planId);
    }

    private Long persistGeneratedPlan(Long userId, String baseLevel, String goal, int dailyHours, AiStudyPlanResult aiPlan) {
        LocalDateTime now = LocalDateTime.now();

        studyPlanMapper.update(null, new LambdaUpdateWrapper<StudyPlanEntity>()
                .eq(StudyPlanEntity::getUserId, userId)
                .eq(StudyPlanEntity::getStatus, STATUS_ACTIVE)
                .eq(StudyPlanEntity::getDeleted, false)
                .set(StudyPlanEntity::getStatus, STATUS_ARCHIVED)
                .set(StudyPlanEntity::getEndedAt, now));

        StudyPlanEntity plan = new StudyPlanEntity();
        plan.setUserId(userId);
        plan.setTitle(aiPlan.title());
        plan.setSummary(aiPlan.summary());
        plan.setBaseLevel(baseLevel);
        plan.setGoal(goal);
        plan.setEstimatedWeeks(aiPlan.estimatedWeeks());
        plan.setDailyHours(dailyHours);
        plan.setStatus(STATUS_ACTIVE);
        plan.setCurrentPhaseNo(1);
        plan.setGeneratedBy("AI");
        plan.setStartedAt(now);
        plan.setEndedAt(null);
        plan.setDeleted(false);
        if (studyPlanMapper.insert(plan) != 1 || plan.getId() == null) {
            throw new BusinessException("生成学习计划失败");
        }

        for (int i = 0; i < aiPlan.phases().size(); i++) {
            AiStudyPlanPhase aiPhase = aiPlan.phases().get(i);
            StudyPlanPhaseEntity phaseEntity = new StudyPlanPhaseEntity();
            phaseEntity.setPlanId(plan.getId());
            phaseEntity.setPhaseNo(i + 1);
            phaseEntity.setTitle(aiPhase.title());
            phaseEntity.setDescription(aiPhase.description());
            if (studyPlanPhaseMapper.insert(phaseEntity) != 1 || phaseEntity.getId() == null) {
                throw new BusinessException("生成学习计划阶段失败");
            }

            for (int taskIndex = 0; taskIndex < aiPhase.tasks().size(); taskIndex++) {
                StudyPlanTaskEntity taskEntity = new StudyPlanTaskEntity();
                taskEntity.setPhaseId(phaseEntity.getId());
                taskEntity.setTaskNo(taskIndex + 1);
                taskEntity.setContent(aiPhase.tasks().get(taskIndex));
                taskEntity.setIsCompleted(false);
                taskEntity.setCompletedAt(null);
                if (studyPlanTaskMapper.insert(taskEntity) != 1) {
                    throw new BusinessException("生成学习计划任务失败");
                }
            }
        }

        return plan.getId();
    }

    @Override
    public StudyPlanDetailResponse getPlanDetail(Long userId, Long planId) {
        return buildPlanDetail(requireAccessiblePlan(userId, planId));
    }

    @Override
    @Transactional
    public void deletePlan(Long userId, Long planId) {
        StudyPlanEntity plan = requireAccessiblePlan(userId, planId);
        if (studyPlanMapper.deleteById(plan.getId()) != 1) {
            throw new BusinessException("删除学习计划失败");
        }
    }

    @Override
    @Transactional
    public StudyPlanDetailResponse updateCurrentPhase(Long userId, Long planId, StudyPlanPhaseProgressUpdateRequest request) {
        StudyPlanEntity plan = requireAccessiblePlan(userId, planId);
        List<StudyPlanPhaseEntity> phases = studyPlanPhaseMapper.findByPlanIdOrderByPhaseNoAsc(planId);
        if (phases.isEmpty()) {
            throw new BusinessException("学习计划阶段不存在");
        }

        Integer requestedPhaseNo = request.getCurrentPhaseNo();
        int maxPhaseNo = phases.get(phases.size() - 1).getPhaseNo();
        if (requestedPhaseNo == null || requestedPhaseNo < 1 || requestedPhaseNo > maxPhaseNo) {
            throw new BusinessException("当前阶段超出有效范围");
        }

        plan.setCurrentPhaseNo(requestedPhaseNo);
        recalculateAndPersistPlan(plan, phases, false);
        return getPlanDetail(userId, planId);
    }

    @Override
    @Transactional
    public StudyPlanDetailResponse updateTaskStatus(Long userId, Long planId, Long taskId, StudyPlanTaskStatusUpdateRequest request) {
        StudyPlanEntity plan = requireAccessiblePlan(userId, planId);
        StudyPlanTaskEntity task = studyPlanTaskMapper.selectByIdAndPlanIdAndUserId(taskId, planId, userId);
        if (task == null) {
            throw new BusinessException("学习任务不存在");
        }

        boolean completed = Boolean.TRUE.equals(request.getCompleted());
        LocalDateTime now = LocalDateTime.now();
        LambdaUpdateWrapper<StudyPlanTaskEntity> updateWrapper = new LambdaUpdateWrapper<StudyPlanTaskEntity>()
                .eq(StudyPlanTaskEntity::getId, taskId)
                .set(StudyPlanTaskEntity::getIsCompleted, completed);
        if (completed) {
            updateWrapper.set(StudyPlanTaskEntity::getCompletedAt, now);
        } else {
            updateWrapper.setSql("completed_at = NULL");
        }
        if (studyPlanTaskMapper.update(null, updateWrapper) != 1) {
            throw new BusinessException("更新任务状态失败");
        }

        recalculateAndPersistPlan(plan, studyPlanPhaseMapper.findByPlanIdOrderByPhaseNoAsc(planId), true);
        return getPlanDetail(userId, planId);
    }

    private StudyPlanEntity requireAccessiblePlan(Long userId, Long planId) {
        StudyPlanEntity plan = studyPlanMapper.selectByIdAndUserId(planId, userId);
        if (plan == null) {
            throw new BusinessException("学习计划不存在");
        }
        return plan;
    }

    private StudyPlanDetailResponse buildPlanDetail(StudyPlanEntity plan) {
        List<StudyPlanPhaseEntity> phases = studyPlanPhaseMapper.findByPlanIdOrderByPhaseNoAsc(plan.getId());
        List<StudyPlanTaskEntity> tasks = studyPlanTaskMapper.findByPlanIdOrderByPhaseNoAscTaskNoAsc(plan.getId());
        Map<Long, List<StudyPlanTaskEntity>> tasksByPhaseId = tasks.stream()
                .collect(Collectors.groupingBy(StudyPlanTaskEntity::getPhaseId, LinkedHashMap::new, Collectors.toList()));

        int estimatedWeeks = plan.getEstimatedWeeks() != null && plan.getEstimatedWeeks() > 0
                ? plan.getEstimatedWeeks()
                : resolveEstimatedWeeks(plan.getBaseLevel(), plan.getDailyHours());
        int phaseCount = Math.max(phases.size(), 1);
        List<StudyPlanPhaseResponse> phaseResponses = phases.stream()
                .map(phase -> {
                    List<StudyPlanTaskEntity> phaseTasks = tasksByPhaseId.getOrDefault(phase.getId(), List.of());
                    boolean phaseCompleted = isPhaseCompleted(phaseTasks);
                    return StudyPlanPhaseResponse.builder()
                            .id(phase.getId())
                            .phaseNo(phase.getPhaseNo())
                            .weekLabel(buildWeekLabel(phase.getPhaseNo(), phaseCount, estimatedWeeks))
                            .title(phase.getTitle())
                            .description(phase.getDescription())
                            .current(Objects.equals(phase.getPhaseNo(), plan.getCurrentPhaseNo()) && !STATUS_COMPLETED.equals(plan.getStatus()))
                            .completed(phaseCompleted)
                            .tasks(phaseTasks.stream().map(this::toTaskResponse).toList())
                            .build();
                })
                .toList();

        return StudyPlanDetailResponse.builder()
                .id(plan.getId())
                .title(StringUtils.hasText(plan.getTitle()) ? plan.getTitle() : buildPlanTitle(plan.getGoal()))
                .summary(StringUtils.hasText(plan.getSummary()) ? plan.getSummary() : buildSummary(plan.getBaseLevel(), plan.getGoal(), plan.getDailyHours()))
                .estimatedWeeks(estimatedWeeks)
                .dailyHoursLabel(formatDailyHoursLabel(plan.getDailyHours()))
                .baseLevel(plan.getBaseLevel())
                .goal(plan.getGoal())
                .generatedAt(plan.getCreatedAt())
                .status(plan.getStatus())
                .currentPhaseNo(plan.getCurrentPhaseNo())
                .phases(phaseResponses)
                .build();
    }

    private StudyPlanSummaryResponse toPlanSummaryResponse(StudyPlanEntity plan) {
        int estimatedWeeks = plan.getEstimatedWeeks() != null && plan.getEstimatedWeeks() > 0
                ? plan.getEstimatedWeeks()
                : resolveEstimatedWeeks(plan.getBaseLevel(), plan.getDailyHours());
        return StudyPlanSummaryResponse.builder()
                .id(plan.getId())
                .title(StringUtils.hasText(plan.getTitle()) ? plan.getTitle() : buildPlanTitle(plan.getGoal()))
                .summary(StringUtils.hasText(plan.getSummary()) ? plan.getSummary() : buildSummary(plan.getBaseLevel(), plan.getGoal(), plan.getDailyHours()))
                .estimatedWeeks(estimatedWeeks)
                .dailyHoursLabel(formatDailyHoursLabel(plan.getDailyHours()))
                .status(plan.getStatus())
                .generatedAt(plan.getCreatedAt())
                .build();
    }

    private StudyPlanTaskResponse toTaskResponse(StudyPlanTaskEntity taskEntity) {
        return StudyPlanTaskResponse.builder()
                .id(taskEntity.getId())
                .taskNo(taskEntity.getTaskNo())
                .content(taskEntity.getContent())
                .completed(Boolean.TRUE.equals(taskEntity.getIsCompleted()))
                .completedAt(taskEntity.getCompletedAt())
                .build();
    }

    private void recalculateAndPersistPlan(StudyPlanEntity plan, List<StudyPlanPhaseEntity> phases, boolean allowAutoAdvance) {
        if (phases.isEmpty()) {
            throw new BusinessException("学习计划阶段不存在");
        }

        List<StudyPlanTaskEntity> tasks = studyPlanTaskMapper.findByPlanIdOrderByPhaseNoAscTaskNoAsc(plan.getId());
        Map<Long, List<StudyPlanTaskEntity>> tasksByPhaseId = tasks.stream()
                .collect(Collectors.groupingBy(StudyPlanTaskEntity::getPhaseId, LinkedHashMap::new, Collectors.toList()));

        int maxPhaseNo = phases.get(phases.size() - 1).getPhaseNo();
        int currentPhaseNo = normalizeCurrentPhaseNo(plan.getCurrentPhaseNo(), maxPhaseNo);
        boolean allCompleted = true;

        for (StudyPlanPhaseEntity phase : phases) {
            boolean phaseCompleted = isPhaseCompleted(tasksByPhaseId.getOrDefault(phase.getId(), List.of()));
            if (!phaseCompleted) {
                allCompleted = false;
            }
        }

        if (allCompleted) {
            currentPhaseNo = maxPhaseNo;
        } else if (allowAutoAdvance) {
            while (currentPhaseNo < maxPhaseNo) {
                StudyPlanPhaseEntity currentPhase = null;
                for (StudyPlanPhaseEntity phase : phases) {
                    if (Objects.equals(phase.getPhaseNo(), currentPhaseNo)) {
                        currentPhase = phase;
                        break;
                    }
                }
                if (currentPhase == null) {
                    break;
                }
                boolean currentPhaseCompleted = isPhaseCompleted(tasksByPhaseId.getOrDefault(currentPhase.getId(), List.of()));
                if (!currentPhaseCompleted) {
                    break;
                }
                currentPhaseNo++;
            }
        }

        LocalDateTime endedAt = allCompleted ? LocalDateTime.now() : null;
        LambdaUpdateWrapper<StudyPlanEntity> updateWrapper = new LambdaUpdateWrapper<StudyPlanEntity>()
                .eq(StudyPlanEntity::getId, plan.getId())
                .set(StudyPlanEntity::getCurrentPhaseNo, currentPhaseNo)
                .set(StudyPlanEntity::getStatus, allCompleted ? STATUS_COMPLETED : STATUS_ACTIVE);
        if (allCompleted) {
            updateWrapper.set(StudyPlanEntity::getEndedAt, endedAt);
        } else {
            updateWrapper.setSql("ended_at = NULL");
        }
        if (studyPlanMapper.update(null, updateWrapper) != 1) {
            throw new BusinessException("更新学习计划状态失败");
        }

        plan.setCurrentPhaseNo(currentPhaseNo);
        plan.setStatus(allCompleted ? STATUS_COMPLETED : STATUS_ACTIVE);
        plan.setEndedAt(endedAt);
    }

    private int normalizeCurrentPhaseNo(Integer currentPhaseNo, int maxPhaseNo) {
        if (currentPhaseNo == null || currentPhaseNo < 1) {
            return 1;
        }
        return Math.min(currentPhaseNo, maxPhaseNo);
    }

    private boolean isPhaseCompleted(List<StudyPlanTaskEntity> phaseTasks) {
        return !phaseTasks.isEmpty() && phaseTasks.stream().allMatch(task -> Boolean.TRUE.equals(task.getIsCompleted()));
    }

    private String normalizeRequiredText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new BusinessException(message);
        }
        return value.trim();
    }

    private int resolveDailyHours(String dailyHoursLabel) {
        String normalized = normalizeRequiredText(dailyHoursLabel, "每日学习时长不能为空");
        return switch (normalized) {
            case "1-2 小时" -> 2;
            case "2-4 小时" -> 4;
            case "4小时以上" -> 6;
            default -> throw new BusinessException("不支持的每日学习时长选项");
        };
    }

    private String formatDailyHoursLabel(Integer dailyHours) {
        int value = dailyHours == null ? 0 : dailyHours;
        if (value <= 2) {
            return "1-2 小时";
        }
        if (value <= 4) {
            return "2-4 小时";
        }
        return "4小时以上";
    }

    private int resolveEstimatedWeeks(String baseLevel, Integer dailyHours) {
        int baseWeeks = switch (baseLevel) {
            case "零基础" -> 12;
            case "了解基本语法" -> 10;
            case "熟悉面向对象" -> 8;
            case "有项目经验" -> 6;
            default -> 8;
        };
        int hours = dailyHours == null ? 2 : dailyHours;
        int adjustment = hours >= 6 ? -2 : (hours >= 4 ? -1 : 0);
        return Math.max(4, baseWeeks + adjustment);
    }

    private String buildWeekLabel(int phaseNo, int phaseCount, int estimatedWeeks) {
        int safePhaseCount = Math.max(phaseCount, 1);
        int safeWeeks = Math.max(estimatedWeeks, safePhaseCount);
        int startWeek = ((phaseNo - 1) * safeWeeks) / safePhaseCount + 1;
        int endWeek = (phaseNo * safeWeeks) / safePhaseCount;
        if (endWeek < startWeek) {
            endWeek = startWeek;
        }
        return startWeek == endWeek ? "第" + startWeek + "周" : "第" + startWeek + "-" + endWeek + "周";
    }

    private String buildPlanTitle(String goal) {
        String normalizedGoal = normalizeRequiredText(goal, "学习目标不能为空");
        String compactGoal = normalizedGoal.length() > 18 ? normalizedGoal.substring(0, 18) + "..." : normalizedGoal;
        return compactGoal + "学习计划";
    }

    private String buildSummary(String baseLevel, String goal, Integer dailyHours) {
        return "当前基础：" + baseLevel + "；目标：" + goal + "；建议每日投入 " + formatDailyHoursLabel(dailyHours) + "，按阶段完成任务并逐步推进。";
    }

    private AiStudyPlanResult generatePlanByAi(Long userId, String baseLevel, String goal, int dailyHours) {
        String inputSummary = "基础：" + baseLevel + "；目标：" + goal + "；每日：" + formatDailyHoursLabel(dailyHours);
        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                userId, null, AgentTraceService.WORKFLOW_STUDY_PLAN, inputSummary
        );
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(AgentRole.PLANNER);
        long stepStartMs = System.currentTimeMillis();
        try {
            ResponseEntity<ChatResponse, AiStudyPlanResult> responseEntity = resolved.taskClient().prompt()
                    .system(buildStudyPlanSystemPrompt())
                    .user(buildStudyPlanUserPrompt(baseLevel, goal, dailyHours))
                    .call()
                    .responseEntity(AiStudyPlanResult.class);
            TokenUsage usage = TokenUsage.from(responseEntity.response());
            AiStudyPlanResult validated = validateAiResult(responseEntity.entity(), goal, baseLevel, dailyHours);
            long latencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            agentTraceService.recordModelStep(
                    runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                    inputSummary, validated.title() + "（" + validated.phases().size() + " 阶段）",
                    Map.of("estimatedWeeks", validated.estimatedWeeks(), "phaseCount", validated.phases().size()),
                    usage, latencyMs
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_COMPLETED, validated.title(), null);
            return validated;
        } catch (BusinessException ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            agentTraceService.recordModelStep(
                    runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_FAILED,
                    inputSummary, null, null, TokenUsage.ZERO, latencyMs
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_FAILED, null, ex.getMessage());
            throw ex;
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            agentTraceService.recordModelStep(
                    runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_FAILED,
                    inputSummary, null, null, TokenUsage.ZERO, latencyMs
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_FAILED, null, ex.getMessage());
            log.warn("AI 生成学习计划失败，baseLevel={}, goal={}", baseLevel, goal, ex);
            throw new BusinessException("AI 生成学习计划失败，请稍后重试");
        }
    }

    private String buildStudyPlanSystemPrompt() {
        return "你是 Java 学习规划专家。请基于用户输入生成结构化学习计划，并且只能返回 JSON，不要输出 Markdown、解释、注释、代码块标记或额外文本。"
                + "JSON 字段固定为：title、summary、estimatedWeeks、phases。"
                + "phases 为数组，每个元素固定包含 title、description、tasks。"
                + "tasks 必须是字符串数组，每个任务要具体、可执行、适合 Java 学习。"
                + "要求阶段数为 3 到 5 个，每个阶段任务数为 3 到 5 个，全部使用中文。"
                + "estimatedWeeks 必须是 4 到 24 的整数。";
    }

    private String buildStudyPlanUserPrompt(String baseLevel, String goal, int dailyHours) {
        return "请为下面的用户生成详细学习计划 JSON：\n"
                + "当前基础：" + baseLevel + "\n"
                + "学习目标详情：" + goal + "\n"
                + "每日可投入小时数：" + dailyHours + "\n"
                + "dailyHoursLabel：" + formatDailyHoursLabel(dailyHours) + "\n\n"
                + "返回格式示例：\n"
                + "{\n"
                + "  \"title\": \"30 天 Java Web 入门学习计划\",\n"
                + "  \"summary\": \"先补齐语法和数据库基础，再完成 Spring Boot 接口开发入门。\",\n"
                + "  \"estimatedWeeks\": 6,\n"
                + "  \"phases\": [\n"
                + "    {\n"
                + "      \"title\": \"阶段标题\",\n"
                + "      \"description\": \"阶段描述\",\n"
                + "      \"tasks\": [\"任务1\", \"任务2\", \"任务3\"]\n"
                + "    }\n"
                + "  ]\n"
                + "}\n\n"
                + "注意：\n"
                + "1. 仅返回合法 JSON。\n"
                + "2. 不要使用 ```json 包裹。\n"
                + "3. title、summary 必须贴合用户目标详情。\n"
                + "4. 每个任务必须足够具体，能够直接执行。";
    }

    private AiStudyPlanResult validateAiResult(AiStudyPlanResult rawResult, String goal, String baseLevel, int dailyHours) {
        if (rawResult == null) {
            throw new BusinessException("AI 返回内容为空");
        }

        String title = StringUtils.hasText(rawResult.title()) ? rawResult.title().trim() : buildPlanTitle(goal);
        String summary = StringUtils.hasText(rawResult.summary()) ? rawResult.summary().trim() : buildSummary(baseLevel, goal, dailyHours);
        int estimatedWeeks = rawResult.estimatedWeeks() != null && rawResult.estimatedWeeks() > 0
                ? rawResult.estimatedWeeks()
                : resolveEstimatedWeeks(baseLevel, dailyHours);
        if (estimatedWeeks < 4) {
            estimatedWeeks = 4;
        }
        if (estimatedWeeks > 24) {
            estimatedWeeks = 24;
        }

        List<AiStudyPlanPhase> phases = normalizeAiPhases(rawResult.phases());
        if (phases.isEmpty()) {
            throw new BusinessException("AI 返回的学习阶段为空");
        }

        return new AiStudyPlanResult(title, summary, estimatedWeeks, phases);
    }

    private List<AiStudyPlanPhase> normalizeAiPhases(List<AiStudyPlanPhase> phases) {
        if (phases == null) {
            return List.of();
        }
        return phases.stream()
                .filter(Objects::nonNull)
                .map(phase -> {
                    String title = StringUtils.hasText(phase.title()) ? phase.title().trim() : null;
                    String description = StringUtils.hasText(phase.description()) ? phase.description().trim() : "按阶段完成本阶段目标与任务。";
                    List<String> tasks = phase.tasks() == null ? List.of() : phase.tasks().stream()
                            .filter(StringUtils::hasText)
                            .map(String::trim)
                            .distinct()
                            .toList();
                    if (!StringUtils.hasText(title) || tasks.isEmpty()) {
                        return null;
                    }
                    return new AiStudyPlanPhase(title, description, tasks);
                })
                .filter(Objects::nonNull)
                .toList();
    }

    private record AiStudyPlanResult(String title,
                                     String summary,
                                     Integer estimatedWeeks,
                                     List<AiStudyPlanPhase> phases) {
    }

    private record AiStudyPlanPhase(String title,
                                    String description,
                                    List<String> tasks) {
    }
}
