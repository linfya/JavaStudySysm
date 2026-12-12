package com.javastudysysm.agent.ai.tools;

import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.rag.KnowledgeRagService;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.entity.ErrorBookItemEntity;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import com.javastudysysm.agent.entity.StudyPlanEntity;
import com.javastudysysm.agent.entity.StudyPlanPhaseEntity;
import com.javastudysysm.agent.entity.StudyPlanTaskEntity;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseQuestionMapper;
import com.javastudysysm.agent.mapper.StudyPlanMapper;
import com.javastudysysm.agent.mapper.StudyPlanPhaseMapper;
import com.javastudysysm.agent.mapper.StudyPlanTaskMapper;
import com.javastudysysm.agent.service.LearnerMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 面向学习 Agent 的用户隔离业务工具集。
 * <p>
 * 安全设计：{@code userId} 只能由后端编排层通过 {@link ToolContext} 注入，严禁作为模型工具参数暴露，
 * 避免提示词注入导致越权访问他人数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LearnerContextTools {

    public static final String CTX_USER_ID = "userId";
    public static final String CTX_RUN_CONTEXT = "runContext";
    public static final String CTX_RESOLVED_MODEL = "resolvedModel";
    public static final String CTX_EVENT_EMITTER = "eventEmitter";

    private final StudyPlanMapper studyPlanMapper;
    private final StudyPlanPhaseMapper studyPlanPhaseMapper;
    private final StudyPlanTaskMapper studyPlanTaskMapper;
    private final ErrorBookItemMapper errorBookItemMapper;
    private final ExerciseQuestionMapper exerciseQuestionMapper;
    private final KnowledgeRagService knowledgeRagService;
    private final LearnerMasteryService learnerMasteryService;
    private final AgentTraceService agentTraceService;

    @Tool(name = "getCurrentStudyPlan", description = "查询当前登录用户正在进行中的 Java 学习计划、当前阶段与待完成任务")
    public String getCurrentStudyPlan(ToolContext toolContext) {
        return executeTool("getCurrentStudyPlan", Map.of(), toolContext, () -> {
            Long userId = requireUserId(toolContext);
            StudyPlanEntity plan = studyPlanMapper.selectCurrentActiveByUserId(userId);
            if (plan == null) {
                return "当前用户尚未创建进行中的学习计划。";
            }
            List<StudyPlanPhaseEntity> phases = studyPlanPhaseMapper.findByPlanIdOrderByPhaseNoAsc(plan.getId());
            List<StudyPlanTaskEntity> tasks = studyPlanTaskMapper.findByPlanIdOrderByPhaseNoAscTaskNoAsc(plan.getId());

            StringBuilder sb = new StringBuilder();
            sb.append("计划标题：").append(plan.getTitle()).append('\n');
            sb.append("当前基础：").append(plan.getBaseLevel()).append("，目标：").append(plan.getGoal()).append('\n');
            sb.append("预计周数：").append(plan.getEstimatedWeeks()).append(" 周，当前阶段：第 ").append(plan.getCurrentPhaseNo()).append(" 阶段\n");
            for (StudyPlanPhaseEntity phase : phases) {
                sb.append("- 阶段 ").append(phase.getPhaseNo()).append("：").append(phase.getTitle()).append('\n');
                for (StudyPlanTaskEntity task : tasks) {
                    if (phase.getId().equals(task.getPhaseId())) {
                        String mark = Boolean.TRUE.equals(task.getIsCompleted()) ? "[已完成]" : "[待完成]";
                        sb.append("  ").append(mark).append(' ').append(task.getContent()).append('\n');
                    }
                }
            }
            return sb.toString();
        });
    }

    @Tool(name = "listUnmasteredErrors", description = "查询当前登录用户尚未掌握的 Java 错题列表，用于针对性讲解、出题或学习规划")
    public String listUnmasteredErrors(
            @ToolParam(description = "最多返回条数，建议 3 到 8") Integer limit,
            ToolContext toolContext) {
        int safeLimit = limit == null ? 5 : Math.max(1, Math.min(limit, 10));
        return executeTool("listUnmasteredErrors", Map.of("limit", safeLimit), toolContext, () -> {
            Long userId = requireUserId(toolContext);
            List<ErrorBookItemEntity> items = errorBookItemMapper.findByUserId(userId);
            List<String> lines = new ArrayList<>();
            for (ErrorBookItemEntity item : items) {
                if (Boolean.TRUE.equals(item.getMastered())) {
                    continue;
                }
                ExerciseQuestionEntity question = exerciseQuestionMapper.selectEnabledById(item.getExerciseId());
                if (question == null) {
                    continue;
                }
                lines.add(String.format("- [%s/%s] %s（复盘次数：%d）",
                        question.getCategoryCode(),
                        question.getDifficulty(),
                        question.getTitle(),
                        item.getReviewCount() == null ? 0 : item.getReviewCount()));
                if (lines.size() >= safeLimit) {
                    break;
                }
            }
            if (lines.isEmpty()) {
                return "当前用户暂无未掌握的错题记录。";
            }
            return "未掌握错题：\n" + String.join("\n", lines);
        });
    }

    @Tool(name = "searchKnowledgeTopics", description = "基于 Redis Stack 向量 RAG（带关键词降级）语义检索平台 Java 知识库，返回带来源标注的知识片段")
    public String searchKnowledgeTopics(
            @ToolParam(description = "检索问题或关键词，例如 HashMap 扩容机制、线程池核心参数、JVM 垃圾回收") String keyword,
            ToolContext toolContext) {
        String normalized = StringUtils.hasText(keyword) ? keyword.trim() : "";
        return executeTool("searchKnowledgeTopics", Map.of("query", normalized), toolContext, () -> {
            if (!StringUtils.hasText(normalized)) {
                return "请提供有效的检索问题或关键词。";
            }
            List<KnowledgeRagService.RetrievedChunk> chunks = knowledgeRagService.search(normalized, 3);
            if (chunks.isEmpty()) {
                return "平台知识库中未检索到与“" + normalized + "”相关的知识片段。";
            }
            StringBuilder sb = new StringBuilder("命中知识库参考片段（请在回答中适当引用来源标题）：\n");
            for (int i = 0; i < chunks.size(); i++) {
                KnowledgeRagService.RetrievedChunk chunk = chunks.get(i);
                String mode = "vector".equals(chunk.source()) ? "向量语义检索" : "关键词检索";
                sb.append(String.format("### [%d] %s（%s%s）\n",
                        i + 1,
                        chunk.title(),
                        mode,
                        chunk.score() != null ? String.format("，相关度 %.2f", chunk.score()) : ""));
                if (StringUtils.hasText(chunk.content())) {
                    sb.append(chunk.content().trim()).append("\n\n");
                }
            }
            return sb.toString();
        });
    }

    @Tool(name = "getLearnerMasteryProfile", description = "查询当前登录用户的 Java 知识点掌握度画像、薄弱环节与待复习知识点")
    public String getLearnerMasteryProfile(
            @ToolParam(description = "返回的薄弱知识点条数，建议 4 到 6") Integer limit,
            ToolContext toolContext) {
        int safeLimit = limit == null ? 5 : Math.max(1, Math.min(limit, 8));
        return executeTool("getLearnerMasteryProfile", Map.of("limit", safeLimit), toolContext, () -> {
            Long userId = requireUserId(toolContext);
            return learnerMasteryService.buildProfileTextForAgent(userId, safeLimit);
        });
    }

    @SuppressWarnings("unchecked")
    private String executeTool(String toolName, Map<String, Object> args, ToolContext ctx, Supplier<String> action) {
        long startMs = System.currentTimeMillis();
        AgentTraceService.RunContext runCtx = ctx != null ? (AgentTraceService.RunContext) ctx.getContext().get(CTX_RUN_CONTEXT) : null;
        ModelRouter.ResolvedModel resolved = ctx != null ? (ModelRouter.ResolvedModel) ctx.getContext().get(CTX_RESOLVED_MODEL) : null;
        Consumer<AgentEvent> emitter = ctx != null ? (Consumer<AgentEvent>) ctx.getContext().get(CTX_EVENT_EMITTER) : null;

        String runId = runCtx != null ? runCtx.getRunId() : null;
        Long conversationId = runCtx != null ? runCtx.getConversationId() : null;
        String agentCode = resolved != null ? resolved.role().code() : "agent";
        String agentName = resolved != null ? resolved.role().displayName() : "智能体";

        if (emitter != null) {
            emitter.accept(AgentEvent.toolCall(runId, conversationId, agentCode, agentName, toolName, args));
        }

        try {
            String result = action.get();
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            String preview = result.length() > 120 ? result.substring(0, 120) + "..." : result;
            if (emitter != null) {
                emitter.accept(AgentEvent.toolResult(runId, conversationId, agentCode, agentName, toolName, preview, latencyMs));
            }
            if (runCtx != null && resolved != null) {
                Map<String, Object> detail = new LinkedHashMap<>();
                detail.put("tool", toolName);
                detail.put("args", args);
                agentTraceService.recordModelStep(
                        runCtx, resolved, AgentTraceService.STEP_TYPE_TOOL, AgentTraceService.STATUS_COMPLETED,
                        toolName + "(" + args + ")", preview, detail, TokenUsage.ZERO, latencyMs
                );
            }
            return result;
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            log.warn("工具 [{}] 执行失败：{}", toolName, ex.getMessage());
            if (emitter != null) {
                emitter.accept(AgentEvent.toolResult(runId, conversationId, agentCode, agentName,
                        toolName, "工具调用失败：" + ex.getMessage(), latencyMs));
            }
            return "工具调用暂时不可用：" + ex.getMessage();
        }
    }

    private Long requireUserId(ToolContext ctx) {
        Object value = ctx != null ? ctx.getContext().get(CTX_USER_ID) : null;
        if (value instanceof Long userId) {
            return userId;
        }
        throw new IllegalStateException("缺少受信任的 userId 上下文");
    }
}
