package com.javastudysysm.agent.ai.graph;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.KeyStrategy;
import com.alibaba.cloud.ai.graph.KeyStrategyFactory;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.entity.ErrorBookItemEntity;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import com.javastudysysm.agent.entity.StudyPlanEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseQuestionMapper;
import com.javastudysysm.agent.mapper.StudyPlanMapper;
import com.javastudysysm.agent.service.LearnerMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * 基于 Spring AI Alibaba {@link StateGraph} 编排的学习计划生成工作流。
 * <p>
 * 节点流转：
 * {@code START → analyzeContext(并行聚合画像/错题/历史计划) → generatePlan(Planner Agent) → validatePlan(规则校验)}
 * 若校验未通过且未超过最大重试轮次（2 轮），通过条件边回环至 {@code generatePlan} 携纠偏反馈自动重写。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StudyPlanGraph {

    private static final int MAX_ATTEMPTS = 2;

    private static final String KEY_PROFILE_CONTEXT = "profileContext";
    private static final String KEY_ERROR_CONTEXT = "errorContext";
    private static final String KEY_HISTORY_CONTEXT = "historyContext";
    private static final String KEY_PLAN_JSON = "planJson";
    private static final String KEY_VALIDATION_ERRORS = "validationErrors";
    private static final String KEY_VALID = "valid";
    private static final String KEY_ATTEMPT = "attempt";

    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final LearnerMasteryService learnerMasteryService;
    private final ErrorBookItemMapper errorBookItemMapper;
    private final ExerciseQuestionMapper exerciseQuestionMapper;
    private final StudyPlanMapper studyPlanMapper;
    private final ObjectMapper objectMapper;
    @Qualifier("agentAsyncExecutor")
    private final AsyncTaskExecutor agentAsyncExecutor;

    public StudyPlanGraphOutput execute(Long userId,
                                        String baseLevel,
                                        String goal,
                                        int dailyHours,
                                        String dailyHoursLabel) {
        String inputSummary = "基础：" + baseLevel + "；目标：" + goal + "；每日：" + dailyHoursLabel;
        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                userId, null, AgentTraceService.WORKFLOW_STUDY_PLAN, inputSummary
        );
        ModelRouter.ResolvedModel plannerModel = modelRouter.resolve(AgentRole.PLANNER);

        try {
            CompiledGraph compiled = buildGraph(runContext, plannerModel, userId, baseLevel, goal, dailyHours, dailyHoursLabel);
            OverAllState finalState = compiled.invoke(Map.of(KEY_ATTEMPT, 0))
                    .orElseThrow(() -> new BusinessException("学习计划工作流未返回结果"));

            String planJson = finalState.value(KEY_PLAN_JSON, "");
            if (!StringUtils.hasText(planJson)) {
                throw new BusinessException("AI 未生成有效的学习计划内容");
            }
            AiStudyPlanDraft draft = normalizeDraft(
                    objectMapper.readValue(planJson, AiStudyPlanDraft.class),
                    baseLevel, goal, dailyHours
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_COMPLETED, draft.title(), null);
            return new StudyPlanGraphOutput(runContext.getRunId(), draft);
        } catch (BusinessException ex) {
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_FAILED, null, ex.getMessage());
            throw ex;
        } catch (Exception ex) {
            log.warn("StudyPlanGraph 执行失败，runId={}：{}", runContext.getRunId(), ex.getMessage(), ex);
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_FAILED, null, ex.getMessage());
            throw new BusinessException("AI 生成学习计划失败，请稍后重试");
        }
    }

    private CompiledGraph buildGraph(AgentTraceService.RunContext runContext,
                                     ModelRouter.ResolvedModel plannerModel,
                                     Long userId,
                                     String baseLevel,
                                     String goal,
                                     int dailyHours,
                                     String dailyHoursLabel) throws Exception {
        KeyStrategyFactory keyStrategyFactory = () -> {
            Map<String, KeyStrategy> strategies = new HashMap<>();
            strategies.put(KEY_PROFILE_CONTEXT, new ReplaceStrategy());
            strategies.put(KEY_ERROR_CONTEXT, new ReplaceStrategy());
            strategies.put(KEY_HISTORY_CONTEXT, new ReplaceStrategy());
            strategies.put(KEY_PLAN_JSON, new ReplaceStrategy());
            strategies.put(KEY_VALIDATION_ERRORS, new ReplaceStrategy());
            strategies.put(KEY_VALID, new ReplaceStrategy());
            strategies.put(KEY_ATTEMPT, new ReplaceStrategy());
            return strategies;
        };

        StateGraph graph = new StateGraph("study-plan-graph", keyStrategyFactory);

        // 节点 1：并行聚合三路学习者上下文（使用独立 agentAsyncExecutor，避免阻塞公共 ForkJoinPool）
        graph.addNode("analyzeContext", AsyncNodeAction.node_async(state -> {
            long start = System.currentTimeMillis();
            CompletableFuture<String> profileFuture = CompletableFuture.supplyAsync(
                    () -> safeBuildProfile(userId), agentAsyncExecutor);
            CompletableFuture<String> errorFuture = CompletableFuture.supplyAsync(
                    () -> safeBuildUnmasteredErrors(userId), agentAsyncExecutor);
            CompletableFuture<String> historyFuture = CompletableFuture.supplyAsync(
                    () -> safeBuildPlanHistory(userId), agentAsyncExecutor);
            CompletableFuture.allOf(profileFuture, errorFuture, historyFuture).join();

            String profileCtx = profileFuture.join();
            String errorCtx = errorFuture.join();
            String historyCtx = historyFuture.join();
            long latency = Math.max(0L, System.currentTimeMillis() - start);

            agentTraceService.recordModelStep(
                    runContext, plannerModel, AgentTraceService.STEP_TYPE_GRAPH_NODE, AgentTraceService.STATUS_COMPLETED,
                    "并行聚合学习者画像、未掌握错题与历史计划",
                    "已完成三路个性化上下文分析",
                    Map.of("node", "analyzeContext", "parallelSources", List.of("learner_mastery", "error_book", "study_plan")),
                    TokenUsage.ZERO, latency
            );

            Map<String, Object> updates = new LinkedHashMap<>();
            updates.put(KEY_PROFILE_CONTEXT, profileCtx);
            updates.put(KEY_ERROR_CONTEXT, errorCtx);
            updates.put(KEY_HISTORY_CONTEXT, historyCtx);
            return updates;
        }));

        // 节点 2：Planner Agent 生成（或根据校验反馈重写）结构化学习计划
        graph.addNode("generatePlan", AsyncNodeAction.node_async(state -> {
            int attempt = state.value(KEY_ATTEMPT, 0) + 1;
            String profileCtx = state.value(KEY_PROFILE_CONTEXT, "");
            String errorCtx = state.value(KEY_ERROR_CONTEXT, "");
            String historyCtx = state.value(KEY_HISTORY_CONTEXT, "");
            String prevValidationErrors = state.value(KEY_VALIDATION_ERRORS, "");

            long start = System.currentTimeMillis();
            ResponseEntity<ChatResponse, AiStudyPlanDraft> response = plannerModel.taskClient().prompt()
                    .system(buildSystemPrompt())
                    .user(buildUserPrompt(baseLevel, goal, dailyHours, dailyHoursLabel,
                            profileCtx, errorCtx, historyCtx, prevValidationErrors, attempt))
                    .call()
                    .responseEntity(AiStudyPlanDraft.class);

            long latency = Math.max(0L, System.currentTimeMillis() - start);
            TokenUsage usage = TokenUsage.from(response.response());
            AiStudyPlanDraft draft = response.entity();
            String serialized = draft != null ? objectMapper.writeValueAsString(draft) : "";

            agentTraceService.recordModelStep(
                    runContext, plannerModel, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                    "第 " + attempt + " 轮生成学习计划（基础：" + baseLevel + "）",
                    draft != null && StringUtils.hasText(draft.title()) ? draft.title() : "已返回计划草稿",
                    Map.of("node", "generatePlan", "attempt", attempt,
                            "phaseCount", draft != null && draft.phases() != null ? draft.phases().size() : 0),
                    usage, latency
            );

            Map<String, Object> updates = new LinkedHashMap<>();
            updates.put(KEY_ATTEMPT, attempt);
            updates.put(KEY_PLAN_JSON, serialized);
            return updates;
        }));

        // 节点 3：规则校验器（检查阶段数 3~5、任务数 3~5、周数 4~24）
        graph.addNode("validatePlan", AsyncNodeAction.node_async(state -> {
            long start = System.currentTimeMillis();
            String planJson = state.value(KEY_PLAN_JSON, "");
            int attempt = state.value(KEY_ATTEMPT, 1);

            List<String> issues = new ArrayList<>();
            if (!StringUtils.hasText(planJson)) {
                issues.add("计划内容为空");
            } else {
                AiStudyPlanDraft draft = objectMapper.readValue(planJson, AiStudyPlanDraft.class);
                if (draft == null) {
                    issues.add("计划对象为空");
                } else {
                    if (!StringUtils.hasText(draft.title())) {
                        issues.add("缺少计划标题 title");
                    }
                    if (draft.estimatedWeeks() == null || draft.estimatedWeeks() < 4 || draft.estimatedWeeks() > 24) {
                        issues.add("estimatedWeeks 必须在 4 到 24 之间");
                    }
                    int phaseCount = draft.phases() == null ? 0 : draft.phases().size();
                    if (phaseCount < 3 || phaseCount > 5) {
                        issues.add("阶段数必须为 3 到 5 个，当前为 " + phaseCount);
                    } else {
                        for (int i = 0; i < draft.phases().size(); i++) {
                            AiStudyPlanPhase phase = draft.phases().get(i);
                            if (phase == null || !StringUtils.hasText(phase.title())) {
                                issues.add("第 " + (i + 1) + " 阶段缺少标题");
                            }
                            int taskCount = phase != null && phase.tasks() != null ? phase.tasks().size() : 0;
                            if (taskCount < 3 || taskCount > 5) {
                                issues.add("第 " + (i + 1) + " 阶段任务数应为 3 到 5 个，当前为 " + taskCount);
                            }
                        }
                    }
                }
            }

            boolean valid = issues.isEmpty();
            long latency = Math.max(0L, System.currentTimeMillis() - start);
            String summary = valid
                    ? "计划结构校验通过（第 " + attempt + " 轮）"
                    : "校验发现 " + issues.size() + " 项问题：" + String.join("；", issues);

            agentTraceService.recordModelStep(
                    runContext, plannerModel, AgentTraceService.STEP_TYPE_GRAPH_NODE, AgentTraceService.STATUS_COMPLETED,
                    "校验阶段数量、任务粒度与预计周数", summary,
                    Map.of("node", "validatePlan", "attempt", attempt, "valid", valid, "issues", issues),
                    TokenUsage.ZERO, latency
            );

            Map<String, Object> updates = new LinkedHashMap<>();
            updates.put(KEY_VALID, valid);
            updates.put(KEY_VALIDATION_ERRORS, String.join("；", issues));
            return updates;
        }));

        graph.addEdge(StateGraph.START, "analyzeContext");
        graph.addEdge("analyzeContext", "generatePlan");
        graph.addEdge("generatePlan", "validatePlan");
        graph.addConditionalEdges(
                "validatePlan",
                AsyncEdgeAction.edge_async(state -> {
                    boolean valid = Boolean.TRUE.equals(state.value(KEY_VALID, Boolean.FALSE));
                    int attempt = state.value(KEY_ATTEMPT, 1);
                    return (!valid && attempt < MAX_ATTEMPTS) ? "retry" : "done";
                }),
                Map.of("retry", "generatePlan", "done", StateGraph.END)
        );

        return graph.compile();
    }

    private String safeBuildProfile(Long userId) {
        try {
            return learnerMasteryService.buildProfileTextForAgent(userId, 5);
        } catch (Exception ex) {
            return "暂无画像数据";
        }
    }

    private String safeBuildUnmasteredErrors(Long userId) {
        try {
            List<ErrorBookItemEntity> items = errorBookItemMapper.findByUserId(userId);
            List<String> titles = new ArrayList<>();
            for (ErrorBookItemEntity item : items) {
                if (Boolean.TRUE.equals(item.getMastered())) {
                    continue;
                }
                ExerciseQuestionEntity q = exerciseQuestionMapper.selectEnabledById(item.getExerciseId());
                if (q != null) {
                    titles.add(q.getTitle() + " (" + q.getCategoryCode() + ")");
                }
                if (titles.size() >= 5) {
                    break;
                }
            }
            return titles.isEmpty() ? "暂无未掌握错题" : "未掌握错题：" + String.join("、", titles);
        } catch (Exception ex) {
            return "暂无错题数据";
        }
    }

    private String safeBuildPlanHistory(Long userId) {
        try {
            List<StudyPlanEntity> plans = studyPlanMapper.selectByUserIdOrderByStatusAndCreatedAtDesc(userId);
            if (plans.isEmpty()) {
                return "首次制定学习计划";
            }
            StudyPlanEntity latest = plans.get(0);
            return "上一份计划：《" + latest.getTitle() + "》（状态：" + latest.getStatus()
                    + "，推进至第 " + latest.getCurrentPhaseNo() + " 阶段）";
        } catch (Exception ex) {
            return "暂无历史计划";
        }
    }

    private String buildSystemPrompt() {
        return "你是 Java 学习规划专家（Planner Agent）。请结合用户的当前基础、目标、每日时长以及个人知识点掌握度画像和未掌握错题，"
                + "生成高度个性化的结构化学习计划 JSON，不要输出 Markdown 代码块标记或额外说明。"
                + "JSON 字段固定为：title、summary、estimatedWeeks、phases。"
                + "phases 为数组（严格 3 到 5 个阶段），每个元素固定包含 title、description、tasks（严格 3 到 5 个具体可执行中文任务）。"
                + "estimatedWeeks 必须是 4 到 24 的整数。优先在前期阶段补齐用户的薄弱知识点与错题领域。";
    }

    private String buildUserPrompt(String baseLevel, String goal, int dailyHours, String dailyHoursLabel,
                                   String profileCtx, String errorCtx, String historyCtx,
                                   String prevValidationErrors, int attempt) {
        StringBuilder sb = new StringBuilder();
        sb.append("请生成结构化 Java 学习计划 JSON：\n")
                .append("当前基础：").append(baseLevel).append('\n')
                .append("学习目标：").append(goal).append('\n')
                .append("每日学习时长：").append(dailyHoursLabel).append("（约 ").append(dailyHours).append(" 小时）\n\n")
                .append("【个性化上下文分析】\n")
                .append("1. 知识掌握度画像：").append(profileCtx).append('\n')
                .append("2. 错题本情况：").append(errorCtx).append('\n')
                .append("3. 历史计划参考：").append(historyCtx).append("\n\n");
        if (attempt > 1 && StringUtils.hasText(prevValidationErrors)) {
            sb.append("【重要：上一轮输出未通过结构校验，请务必修正以下问题】\n")
                    .append(prevValidationErrors).append("\n\n");
        }
        sb.append("严格要求：阶段数 3~5 个，每阶段任务 3~5 条，estimatedWeeks 在 4~24 之间，全部使用中文。");
        return sb.toString();
    }

    private AiStudyPlanDraft normalizeDraft(AiStudyPlanDraft raw, String baseLevel, String goal, int dailyHours) {
        if (raw == null) {
            throw new BusinessException("AI 返回的学习计划为空");
        }
        String compactGoal = goal.length() > 18 ? goal.substring(0, 18) + "..." : goal;
        String title = StringUtils.hasText(raw.title()) ? raw.title().trim() : compactGoal + "学习计划";
        String summary = StringUtils.hasText(raw.summary())
                ? raw.summary().trim()
                : "结合当前基础（" + baseLevel + "）与个人薄弱点制定的分阶段学习路线。";
        int weeks = raw.estimatedWeeks() != null && raw.estimatedWeeks() > 0 ? raw.estimatedWeeks() : 8;
        weeks = Math.max(4, Math.min(24, weeks));

        List<AiStudyPlanPhase> phases = raw.phases() == null ? List.of() : raw.phases().stream()
                .filter(Objects::nonNull)
                .map(phase -> {
                    String pTitle = StringUtils.hasText(phase.title()) ? phase.title().trim() : null;
                    String pDesc = StringUtils.hasText(phase.description()) ? phase.description().trim() : "按阶段推进本阶段学习任务。";
                    List<String> tasks = phase.tasks() == null ? List.of() : phase.tasks().stream()
                            .filter(StringUtils::hasText)
                            .map(String::trim)
                            .distinct()
                            .toList();
                    if (!StringUtils.hasText(pTitle) || tasks.isEmpty()) {
                        return null;
                    }
                    return new AiStudyPlanPhase(pTitle, pDesc, tasks);
                })
                .filter(Objects::nonNull)
                .toList();
        if (phases.isEmpty()) {
            throw new BusinessException("AI 返回的学习阶段为空");
        }
        return new AiStudyPlanDraft(title, summary, weeks, phases);
    }

    public record StudyPlanGraphOutput(String runId, AiStudyPlanDraft plan) {
    }

    public record AiStudyPlanDraft(String title, String summary, Integer estimatedWeeks, List<AiStudyPlanPhase> phases) {
    }

    public record AiStudyPlanPhase(String title, String description, List<String> tasks) {
    }
}
