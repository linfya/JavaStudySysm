package com.javastudysysm.agent.ai.trace;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.dto.agent.AgentRunDetailResponse;
import com.javastudysysm.agent.dto.agent.AgentRunSummaryResponse;
import com.javastudysysm.agent.dto.agent.AgentStepResponse;
import com.javastudysysm.agent.entity.AgentRunEntity;
import com.javastudysysm.agent.entity.AgentStepEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.AgentRunMapper;
import com.javastudysysm.agent.mapper.AgentStepMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 多 Agent 运行追踪服务：记录每次工作流运行与各步骤明细，并对外提供监控/回放查询。
 * <p>
 * 写库采用降级容错策略：即使追踪表尚未迁移或临时不可用，也只记警告日志，不中断用户主流程。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AgentTraceService {

    public static final String WORKFLOW_CHAT = "CHAT";
    public static final String WORKFLOW_STUDY_PLAN = "STUDY_PLAN";
    public static final String WORKFLOW_EXERCISE_GRADING = "EXERCISE_GRADING";

    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_COMPLETED = "COMPLETED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CANCELLED = "CANCELLED";

    public static final String STEP_TYPE_LLM = "LLM";
    public static final String STEP_TYPE_TOOL = "TOOL";
    public static final String STEP_TYPE_GRAPH_NODE = "GRAPH_NODE";
    public static final String STEP_TYPE_SANDBOX = "SANDBOX";
    public static final String STEP_TYPE_REVIEW = "REVIEW";

    private static final int SUMMARY_LIMIT = 480;
    private static final int STEP_SUMMARY_LIMIT = 960;

    private final AgentRunMapper agentRunMapper;
    private final AgentStepMapper agentStepMapper;
    private final ObjectMapper objectMapper;

    public RunContext startRun(Long userId, Long conversationId, String workflow, String inputSummary) {
        String runId = "run_" + UUID.randomUUID().toString().replace("-", "");
        RunContext context = new RunContext(runId, userId, conversationId, workflow, System.currentTimeMillis());

        AgentRunEntity entity = new AgentRunEntity();
        entity.setRunId(runId);
        entity.setUserId(userId);
        entity.setConversationId(conversationId);
        entity.setWorkflow(workflow);
        entity.setStatus(STATUS_RUNNING);
        entity.setInputSummary(abbreviate(inputSummary, SUMMARY_LIMIT));
        entity.setPromptTokens(0);
        entity.setCompletionTokens(0);
        entity.setTotalTokens(0);
        entity.setLatencyMs(0L);
        try {
            agentRunMapper.insert(entity);
            context.markPersisted();
        } catch (Exception ex) {
            log.warn("写入 agent_run 失败（请确认已执行 migrate_agent_trace.sql），runId={}，错误={}", runId, ex.getMessage());
        }
        return context;
    }

    public void recordModelStep(RunContext context,
                                ModelRouter.ResolvedModel resolved,
                                String stepType,
                                String status,
                                String inputSummary,
                                String outputSummary,
                                Map<String, Object> detail,
                                TokenUsage usage,
                                long latencyMs) {
        TokenUsage safeUsage = usage == null ? TokenUsage.ZERO : usage;
        context.addUsage(safeUsage);
        int seqNo = context.nextSeqNo();

        if (!context.isPersisted()) {
            return;
        }

        AgentStepEntity step = new AgentStepEntity();
        step.setRunId(context.getRunId());
        step.setSeqNo(seqNo);
        step.setAgent(resolved.role().code());
        step.setAgentName(resolved.role().displayName());
        step.setStepType(StringUtils.hasText(stepType) ? stepType : STEP_TYPE_LLM);
        step.setProvider(resolved.provider());
        step.setModel(resolved.model());
        step.setFallbackUsed(resolved.fallbackUsed());
        step.setStatus(StringUtils.hasText(status) ? status : STATUS_COMPLETED);
        step.setInputSummary(abbreviate(inputSummary, STEP_SUMMARY_LIMIT));
        step.setOutputSummary(abbreviate(outputSummary, STEP_SUMMARY_LIMIT));
        step.setDetailJson(toJsonOrNull(detail));
        step.setPromptTokens(safeUsage.promptTokens());
        step.setCompletionTokens(safeUsage.completionTokens());
        step.setTotalTokens(safeUsage.totalTokens());
        step.setLatencyMs(Math.max(0L, latencyMs));

        try {
            agentStepMapper.insert(step);
        } catch (Exception ex) {
            log.warn("写入 agent_step 失败，runId={}, seqNo={}，错误={}", context.getRunId(), seqNo, ex.getMessage());
        }
    }

    public void finishRun(RunContext context, String status, String outputSummary, String errorMessage) {
        if (context == null || !context.tryMarkFinished()) {
            return;
        }
        long totalLatencyMs = context.elapsedMs();
        TokenUsage totalUsage = context.getTotalUsage();
        if (!context.isPersisted()) {
            return;
        }

        try {
            agentRunMapper.updateRunFinish(
                    context.getRunId(),
                    status,
                    abbreviate(outputSummary, SUMMARY_LIMIT),
                    abbreviate(errorMessage, SUMMARY_LIMIT),
                    totalUsage.promptTokens(),
                    totalUsage.completionTokens(),
                    totalUsage.totalTokens(),
                    totalLatencyMs,
                    LocalDateTime.now()
            );
        } catch (Exception ex) {
            log.warn("更新 agent_run 终态失败，runId={}, status={}，错误={}", context.getRunId(), status, ex.getMessage());
        }
    }

    public List<AgentRunSummaryResponse> listRuns(Long userId, Long conversationId, String workflow, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        String normalizedWorkflow = StringUtils.hasText(workflow) ? workflow.trim() : null;
        return agentRunMapper.findRecentByUser(userId, conversationId, normalizedWorkflow, safeLimit)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    public AgentRunDetailResponse getRunDetail(Long userId, String runId) {
        if (!StringUtils.hasText(runId)) {
            throw new BusinessException("runId 不能为空");
        }
        AgentRunEntity run = agentRunMapper.selectByRunIdAndUserId(runId.trim(), userId);
        if (run == null) {
            throw new BusinessException("运行追踪记录不存在");
        }
        List<AgentStepResponse> steps = agentStepMapper.findByRunIdOrderBySeqNoAsc(run.getRunId())
                .stream()
                .map(this::toStepResponse)
                .toList();
        return AgentRunDetailResponse.builder()
                .run(toSummary(run))
                .steps(steps)
                .build();
    }

    private AgentRunSummaryResponse toSummary(AgentRunEntity entity) {
        return AgentRunSummaryResponse.builder()
                .runId(entity.getRunId())
                .conversationId(entity.getConversationId())
                .workflow(entity.getWorkflow())
                .status(entity.getStatus())
                .inputSummary(entity.getInputSummary())
                .outputSummary(entity.getOutputSummary())
                .promptTokens(entity.getPromptTokens())
                .completionTokens(entity.getCompletionTokens())
                .totalTokens(entity.getTotalTokens())
                .latencyMs(entity.getLatencyMs())
                .errorMessage(entity.getErrorMessage())
                .createdAt(entity.getCreatedAt())
                .finishedAt(entity.getFinishedAt())
                .build();
    }

    private AgentStepResponse toStepResponse(AgentStepEntity entity) {
        return AgentStepResponse.builder()
                .id(entity.getId())
                .seqNo(entity.getSeqNo())
                .agent(entity.getAgent())
                .agentName(entity.getAgentName())
                .stepType(entity.getStepType())
                .provider(entity.getProvider())
                .model(entity.getModel())
                .fallbackUsed(entity.getFallbackUsed())
                .status(entity.getStatus())
                .inputSummary(entity.getInputSummary())
                .outputSummary(entity.getOutputSummary())
                .detailJson(entity.getDetailJson())
                .promptTokens(entity.getPromptTokens())
                .completionTokens(entity.getCompletionTokens())
                .totalTokens(entity.getTotalTokens())
                .latencyMs(entity.getLatencyMs())
                .createdAt(entity.getCreatedAt())
                .build();
    }

    private String toJsonOrNull(Map<String, Object> detail) {
        if (detail == null || detail.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private String abbreviate(String text, int maxLength) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        String normalized = text.replace("\r", " ").replace("\n", " ").trim();
        if (normalized.length() <= maxLength) {
            return normalized;
        }
        return normalized.substring(0, maxLength) + "...";
    }

    public static final class RunContext {
        private final String runId;
        private final Long userId;
        private final Long conversationId;
        private final String workflow;
        private final long startedAtMillis;
        private final AtomicInteger stepSeq = new AtomicInteger(0);
        private final AtomicReference<TokenUsage> totalUsage = new AtomicReference<>(TokenUsage.ZERO);
        private final AtomicBoolean persisted = new AtomicBoolean(false);
        private final AtomicBoolean finished = new AtomicBoolean(false);

        RunContext(String runId, Long userId, Long conversationId, String workflow, long startedAtMillis) {
            this.runId = runId;
            this.userId = userId;
            this.conversationId = conversationId;
            this.workflow = workflow;
            this.startedAtMillis = startedAtMillis;
        }

        public String getRunId() {
            return runId;
        }

        public Long getUserId() {
            return userId;
        }

        public Long getConversationId() {
            return conversationId;
        }

        public String getWorkflow() {
            return workflow;
        }

        public int nextSeqNo() {
            return stepSeq.incrementAndGet();
        }

        public void addUsage(TokenUsage usage) {
            if (usage != null && usage.isPositive()) {
                totalUsage.updateAndGet(current -> current.plus(usage));
            }
        }

        public TokenUsage getTotalUsage() {
            return totalUsage.get();
        }

        public long elapsedMs() {
            return Math.max(0L, System.currentTimeMillis() - startedAtMillis);
        }

        void markPersisted() {
            persisted.set(true);
        }

        boolean isPersisted() {
            return persisted.get();
        }

        boolean tryMarkFinished() {
            return finished.compareAndSet(false, true);
        }
    }
}
