package com.javastudysysm.agent.ai.orchestration;

import com.javastudysysm.agent.ai.agents.ProfilerAgent;
import com.javastudysysm.agent.ai.agents.ReviewResult;
import com.javastudysysm.agent.ai.agents.ReviewerAgent;
import com.javastudysysm.agent.ai.agents.RouteDecision;
import com.javastudysysm.agent.ai.agents.RouterAgent;
import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
import com.javastudysysm.agent.ai.tools.LearnerContextTools;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * 多 Agent 对话协同编排引擎。
 * <p>
 * 编排流程：
 * <ol>
 *     <li><b>Router Agent</b>：识别用户意图（TUTOR / CODE / PLAN / EXERCISE）并决定是否启用代码审查闭环；</li>
 *     <li><b>专家协同分支</b>：
 *         <ul>
 *             <li>代码反思闭环（{@code CODE + needsReview}）：Coder 第 1 轮生成初稿 → Reviewer 独立审查 → 通过则直接流式输出，未通过则打回 Coder 第 2 轮修订并实时流式输出；</li>
 *             <li>专家直出流（Tutor / Planner / Examiner / 轻量 Code）：绑定用户隔离业务工具集 {@link LearnerContextTools} 实时流式输出。</li>
 *         </ul>
 *     </li>
 *     <li><b>全链路追踪</b>：每一步均发往 SSE 事件流并落库 {@code agent_run / agent_step}。</li>
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ChatOrchestrator {

    private static final String DEFAULT_ERROR_MESSAGE = "抱歉，消息生成失败，请稍后重试。";
    private static final String DEFAULT_EMPTY_MESSAGE = "抱歉，我暂时没有生成到有效内容，请稍后重试。";
    private static final String DEFAULT_CANCELLED_MESSAGE = "（已停止生成）";
    private static final int STREAM_CHUNK_SIZE = 32;

    private final RouterAgent routerAgent;
    private final ReviewerAgent reviewerAgent;
    private final ProfilerAgent profilerAgent;
    private final ModelRouter modelRouter;
    private final SkillLoader skillLoader;
    private final LearnerContextTools learnerContextTools;
    private final AgentTraceService agentTraceService;
    private final ChatMemory chatMemory;
    @Qualifier("mvcTaskExecutor")
    private final AsyncTaskExecutor taskExecutor;

    public Flux<AgentEvent> orchestrate(OrchestrationRequest req, FinalizeCallback finalizeCallback) {
        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                req.userId(),
                req.conversationId(),
                AgentTraceService.WORKFLOW_CHAT,
                req.question()
        );

        return Flux.create(sink -> {
            AtomicBoolean cancelled = new AtomicBoolean(false);
            AtomicBoolean finalized = new AtomicBoolean(false);
            AtomicReference<Disposable> activeStream = new AtomicReference<>();
            StringBuilder finalContent = new StringBuilder();
            AtomicReference<String> resolvedSkillRef = new AtomicReference<>(req.requestedSkillCode());

            Runnable cancelHandler = () -> {
                if (cancelled.compareAndSet(false, true)) {
                    Disposable d = activeStream.get();
                    if (d != null && !d.isDisposed()) {
                        d.dispose();
                    }
                    finalizeOnce(finalized, finalizeCallback, runContext, resolvedSkillRef.get(),
                            finalContent.toString(), AgentTraceService.STATUS_CANCELLED, DEFAULT_CANCELLED_MESSAGE, "用户主动取消");
                }
            };
            sink.onCancel(cancelHandler::run);

            taskExecutor.execute(() -> {
                try {
                    runPipeline(req, runContext, sink, cancelled, finalized, activeStream,
                            finalContent, resolvedSkillRef, finalizeCallback);
                } catch (Exception ex) {
                    if (!cancelled.get()) {
                        log.warn("多 Agent 编排异常，runId={}", runContext.getRunId(), ex);
                        finalizeOnce(finalized, finalizeCallback, runContext, resolvedSkillRef.get(),
                                finalContent.toString(), AgentTraceService.STATUS_FAILED, DEFAULT_ERROR_MESSAGE, ex.getMessage());
                        safeEmit(sink, cancelled, AgentEvent.error(
                                runContext.getRunId(), req.conversationId(), "orchestrator", DEFAULT_ERROR_MESSAGE
                        ));
                        safeEmit(sink, cancelled, AgentEvent.runEnd(
                                runContext.getRunId(), req.conversationId(),
                                AgentTraceService.STATUS_FAILED, runContext.elapsedMs(), runContext.getTotalUsage()
                        ));
                        sink.complete();
                    }
                }
            });
        }, FluxSink.OverflowStrategy.BUFFER);
    }

    private void runPipeline(OrchestrationRequest req,
                             AgentTraceService.RunContext runContext,
                             FluxSink<AgentEvent> sink,
                             AtomicBoolean cancelled,
                             AtomicBoolean finalized,
                             AtomicReference<Disposable> activeStream,
                             StringBuilder finalContent,
                             AtomicReference<String> resolvedSkillRef,
                             FinalizeCallback finalizeCallback) {
        String runId = runContext.getRunId();
        Long conversationId = req.conversationId();

        // 1. 发出 run_start
        Map<String, Object> runMeta = new LinkedHashMap<>();
        runMeta.put("requestedSkill", req.requestedSkillCode());
        runMeta.put("assistantMessageId", req.assistantMessageId());
        safeEmit(sink, cancelled, AgentEvent.runStart(runId, conversationId, AgentTraceService.WORKFLOW_CHAT, runMeta));
        if (cancelled.get()) {
            return;
        }

        // 2. Router Agent 意图识别与协同决策
        ModelRouter.ResolvedModel routerModel = modelRouter.resolve(AgentRole.ROUTER);
        boolean autoMode = !StringUtils.hasText(req.requestedSkillCode())
                || RouterAgent.AUTO_SKILL_CODE.equalsIgnoreCase(req.requestedSkillCode().trim());
        safeEmit(sink, cancelled, AgentEvent.agentStart(
                runId, conversationId, routerModel,
                autoMode ? "正在分析提问意图并规划协作链路..." : "按指定专家快速分派..."
        ));

        RouterAgent.RoutingOutcome routing = routerAgent.route(
                req.requestedSkillCode(), req.question(), req.studyPlanContext(), req.errorBookContext()
        );
        if (cancelled.get()) {
            return;
        }

        RouteDecision decision = routing.decision();
        String effectiveSkillCode = decision.resolveSkillCode();
        resolvedSkillRef.set(effectiveSkillCode);

        Map<String, Object> routeDetail = new LinkedHashMap<>();
        routeDetail.put("intent", decision.safeIntent().name());
        routeDetail.put("codeMode", decision.safeCodeMode());
        routeDetail.put("targetAgent", decision.resolveTargetRole().code());
        routeDetail.put("targetSkill", effectiveSkillCode);
        routeDetail.put("needsReview", decision.shouldReview());
        routeDetail.put("reason", decision.safeReason());
        routeDetail.put("llmRouted", routing.llmRouted());

        agentTraceService.recordModelStep(
                runContext, routing.resolvedModel(), AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                req.question(), decision.safeReason(), routeDetail, routing.usage(), routing.latencyMs()
        );
        safeEmit(sink, cancelled, AgentEvent.agentEnd(
                runId, conversationId, routing.resolvedModel(),
                decision.safeReason(), routing.latencyMs(), routing.usage(), routeDetail
        ));

        if (cancelled.get()) {
            return;
        }

        // 3. 分支执行
        String userPrompt = buildUserPrompt(req.question(), req.studyPlanContext(), req.errorBookContext());
        if (decision.shouldReview()) {
            executeCodeReviewLoop(req, runContext, decision, userPrompt, sink, cancelled, activeStream, finalContent);
        } else {
            executeDirectExpertStream(req, runContext, decision, userPrompt, sink, cancelled, activeStream, finalContent);
        }

        if (cancelled.get()) {
            return;
        }

        // 4. 终态落库 + run_end
        if (finalContent.isEmpty()) {
            finalContent.append(DEFAULT_EMPTY_MESSAGE);
            safeEmit(sink, cancelled, AgentEvent.token(runId, conversationId, decision.resolveTargetRole().code(), DEFAULT_EMPTY_MESSAGE));
        }

        finalizeOnce(finalized, finalizeCallback, runContext, effectiveSkillCode,
                finalContent.toString(), AgentTraceService.STATUS_COMPLETED, DEFAULT_EMPTY_MESSAGE, null);
        safeEmit(sink, cancelled, AgentEvent.runEnd(
                runId, conversationId, AgentTraceService.STATUS_COMPLETED,
                runContext.elapsedMs(), runContext.getTotalUsage()
        ));
        sink.complete();

        // 对话完成后异步触发 Profiler Agent 更新学习者知识点掌握度画像（不阻塞主响应）
        profilerAgent.profileConversationAsync(req.userId(), conversationId, req.question(), finalContent.toString());
    }

    /**
     * 代码反思协同闭环：Coder 第 1 轮生成 → Reviewer 独立审查 → 通过则流式输出，未通过则打回 Coder 第 2 轮修订。
     */
    private void executeCodeReviewLoop(OrchestrationRequest req,
                                       AgentTraceService.RunContext runContext,
                                       RouteDecision decision,
                                       String userPrompt,
                                       FluxSink<AgentEvent> sink,
                                       AtomicBoolean cancelled,
                                       AtomicReference<Disposable> activeStream,
                                       StringBuilder finalContent) {
        String runId = runContext.getRunId();
        Long conversationId = req.conversationId();
        String skillCode = decision.resolveSkillCode();
        String coderSystemPrompt = skillLoader.getPrompt(skillCode);
        ModelRouter.ResolvedModel coderModel = modelRouter.resolve(AgentRole.CODER);

        // === Round 1: Coder 生成初稿（只读历史记忆，不提前写入，避免被 Reviewer 打回的初稿污染 Redis 记忆） ===
        List<Message> historyMessages = readMemoryQuietly(req.memoryId());
        safeEmit(sink, cancelled, AgentEvent.agentStart(
                runId, conversationId, coderModel,
                "第 1 轮：正在生成代码方案初稿（提交 Reviewer 审查后输出）...",
                Map.of("round", 1, "codeMode", decision.safeCodeMode())
        ));
        long r1Start = System.currentTimeMillis();
        var r1PromptSpec = coderModel.taskClient().prompt().system(coderSystemPrompt);
        if (!historyMessages.isEmpty()) {
            r1PromptSpec = r1PromptSpec.messages(historyMessages);
        }
        ChatResponse r1Response = r1PromptSpec
                .user(userPrompt)
                .call()
                .chatResponse();
        if (cancelled.get()) {
            return;
        }
        long r1Latency = Math.max(0L, System.currentTimeMillis() - r1Start);
        TokenUsage r1Usage = TokenUsage.from(r1Response);
        String draft = extractText(r1Response);
        if (!StringUtils.hasText(draft)) {
            draft = DEFAULT_EMPTY_MESSAGE;
        }

        Map<String, Object> r1Meta = Map.of("round", 1, "codeMode", decision.safeCodeMode(), "draftLength", draft.length());
        agentTraceService.recordModelStep(
                runContext, coderModel, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                req.question(), draft, r1Meta, r1Usage, r1Latency
        );
        safeEmit(sink, cancelled, AgentEvent.agentEnd(
                runId, conversationId, coderModel,
                "第 1 轮初稿已完成，移交 Reviewer 审查", r1Latency, r1Usage, r1Meta
        ));

        // === Reviewer 独立审查 ===
        ModelRouter.ResolvedModel reviewerModel = modelRouter.resolve(AgentRole.REVIEWER);
        safeEmit(sink, cancelled, AgentEvent.agentStart(
                runId, conversationId, reviewerModel,
                "正在审查代码语法、边界条件、并发安全与需求契合度...",
                Map.of("round", 1)
        ));
        ReviewerAgent.ReviewOutcome reviewOutcome = reviewerAgent.review(req.question(), decision.safeCodeMode(), draft, 1);
        if (cancelled.get()) {
            return;
        }
        ReviewResult review = reviewOutcome.result();
        Map<String, Object> reviewMeta = new LinkedHashMap<>();
        reviewMeta.put("round", 1);
        reviewMeta.put("passed", review.isPassed());
        reviewMeta.put("score", review.safeScore());
        reviewMeta.put("issues", review.safeIssues());
        reviewMeta.put("degraded", reviewOutcome.degraded());

        agentTraceService.recordModelStep(
                runContext, reviewOutcome.resolvedModel(), AgentTraceService.STEP_TYPE_REVIEW, AgentTraceService.STATUS_COMPLETED,
                "审查第 1 轮代码初稿", review.safeSummary(), reviewMeta, reviewOutcome.usage(), reviewOutcome.latencyMs()
        );
        safeEmit(sink, cancelled, AgentEvent.agentEnd(
                runId, conversationId, reviewOutcome.resolvedModel(),
                review.safeSummary(), reviewOutcome.latencyMs(), reviewOutcome.usage(), reviewMeta
        ));

        if (review.isPassed()) {
            // 审查通过：将定稿统一写入对话记忆，并分片流式推送给前端
            finalContent.append(draft);
            saveMemoryQuietly(req.memoryId(), req.question(), draft);
            emitTextInChunks(draft, runId, conversationId, AgentRole.CODER.code(), sink, cancelled);
            return;
        }

        // === Round 2: 审查未通过 -> 打回 Coder 修订并实时流式输出 ===
        Map<String, Object> r2StartMeta = new LinkedHashMap<>();
        r2StartMeta.put("round", 2);
        r2StartMeta.put("revisionOfRound", 1);
        r2StartMeta.put("issuesCount", review.safeIssues().size());
        safeEmit(sink, cancelled, AgentEvent.agentStart(
                runId, conversationId, coderModel,
                "第 2 轮：审查打回（" + review.safeScore() + "分），正在按 Reviewer 意见修订...",
                r2StartMeta
        ));

        String revisionPrompt = buildRevisionPrompt(req.question(), draft, review);
        long r2Start = System.currentTimeMillis();
        StreamOutcome r2Outcome = streamClientToSink(
                coderModel.taskClient().prompt()
                        .system(coderSystemPrompt)
                        .user(revisionPrompt)
                        .stream()
                        .chatResponse(),
                runId, conversationId, AgentRole.CODER.code(), sink, cancelled, activeStream
        );
        if (cancelled.get()) {
            return;
        }
        long r2Latency = Math.max(0L, System.currentTimeMillis() - r2Start);
        String revisedText = StringUtils.hasText(r2Outcome.text()) ? r2Outcome.text() : draft;
        finalContent.append(revisedText);
        // 仅将最终修订定稿写入对话记忆，彻底避免第 1 轮缺陷代码污染后续多轮追问
        saveMemoryQuietly(req.memoryId(), req.question(), revisedText);

        Map<String, Object> r2EndMeta = Map.of("round", 2, "revised", true, "codeMode", decision.safeCodeMode());
        agentTraceService.recordModelStep(
                runContext, coderModel, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                "根据审查意见修订代码", revisedText, r2EndMeta, r2Outcome.usage(), r2Latency
        );
        safeEmit(sink, cancelled, AgentEvent.agentEnd(
                runId, conversationId, coderModel,
                "第 2 轮修订完成并已输出", r2Latency, r2Outcome.usage(), r2EndMeta
        ));
    }

    /**
     * 专家直出流（Tutor / Planner / Examiner / 无需审查的轻量 Code），支持主动调用用户隔离工具集。
     */
    private void executeDirectExpertStream(OrchestrationRequest req,
                                           AgentTraceService.RunContext runContext,
                                           RouteDecision decision,
                                           String userPrompt,
                                           FluxSink<AgentEvent> sink,
                                           AtomicBoolean cancelled,
                                           AtomicReference<Disposable> activeStream,
                                           StringBuilder finalContent) {
        String runId = runContext.getRunId();
        Long conversationId = req.conversationId();
        AgentRole targetRole = decision.resolveTargetRole();
        String skillCode = decision.resolveSkillCode();
        String systemPrompt = skillLoader.getPrompt(skillCode);
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(targetRole);

        safeEmit(sink, cancelled, AgentEvent.agentStart(
                runId, conversationId, resolved,
                "正在由 " + targetRole.displayName() + " 解答...",
                Map.of("skillCode", skillCode, "toolsEnabled", true)
        ));

        Consumer<AgentEvent> toolEmitter = event -> safeEmit(sink, cancelled, event);
        Map<String, Object> toolCtx = new LinkedHashMap<>();
        toolCtx.put(LearnerContextTools.CTX_USER_ID, req.userId());
        toolCtx.put(LearnerContextTools.CTX_RUN_CONTEXT, runContext);
        toolCtx.put(LearnerContextTools.CTX_RESOLVED_MODEL, resolved);
        toolCtx.put(LearnerContextTools.CTX_EVENT_EMITTER, toolEmitter);

        long stepStart = System.currentTimeMillis();
        StreamOutcome outcome = streamClientToSink(
                resolved.chatClient().prompt()
                        .advisors(advisors -> advisors.param(ChatMemory.CONVERSATION_ID, req.memoryId()))
                        .system(systemPrompt)
                        .tools(learnerContextTools)
                        .toolContext(toolCtx)
                        .user(userPrompt)
                        .stream()
                        .chatResponse(),
                runId, conversationId, targetRole.code(), sink, cancelled, activeStream
        );
        if (cancelled.get()) {
            return;
        }
        long stepLatency = Math.max(0L, System.currentTimeMillis() - stepStart);
        finalContent.append(outcome.text());

        Map<String, Object> stepMeta = Map.of("skillCode", skillCode, "toolsEnabled", true);
        agentTraceService.recordModelStep(
                runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                req.question(), outcome.text(), stepMeta, outcome.usage(), stepLatency
        );
        safeEmit(sink, cancelled, AgentEvent.agentEnd(
                runId, conversationId, resolved,
                "回答生成完成", stepLatency, outcome.usage(), stepMeta
        ));
    }

    private StreamOutcome streamClientToSink(Flux<ChatResponse> responseFlux,
                                             String runId,
                                             Long conversationId,
                                             String agentCode,
                                             FluxSink<AgentEvent> sink,
                                             AtomicBoolean cancelled,
                                             AtomicReference<Disposable> activeStream) {
        StringBuilder buffer = new StringBuilder();
        AtomicReference<TokenUsage> lastUsage = new AtomicReference<>(TokenUsage.ZERO);
        AtomicReference<Throwable> errorRef = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);

        Disposable disposable = responseFlux.subscribe(
                response -> {
                    if (cancelled.get()) {
                        return;
                    }
                    TokenUsage usage = TokenUsage.from(response);
                    if (usage.isPositive()) {
                        lastUsage.set(usage);
                    }
                    String chunk = extractText(response);
                    if (chunk != null && !chunk.isEmpty()) {
                        buffer.append(chunk);
                        safeEmit(sink, cancelled, AgentEvent.token(runId, conversationId, agentCode, chunk));
                    }
                },
                error -> {
                    errorRef.set(error);
                    latch.countDown();
                },
                latch::countDown
        );
        activeStream.set(disposable);

        try {
            latch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            disposable.dispose();
            cancelled.set(true);
            return new StreamOutcome(buffer.toString(), lastUsage.get());
        } finally {
            activeStream.compareAndSet(disposable, null);
        }

        if (errorRef.get() != null && !cancelled.get()) {
            throw new RuntimeException("模型流式调用失败：" + errorRef.get().getMessage(), errorRef.get());
        }
        return new StreamOutcome(buffer.toString(), lastUsage.get());
    }

    private void emitTextInChunks(String text,
                                  String runId,
                                  Long conversationId,
                                  String agentCode,
                                  FluxSink<AgentEvent> sink,
                                  AtomicBoolean cancelled) {
        int len = text.length();
        for (int i = 0; i < len && !cancelled.get(); i += STREAM_CHUNK_SIZE) {
            int end = Math.min(len, i + STREAM_CHUNK_SIZE);
            safeEmit(sink, cancelled, AgentEvent.token(runId, conversationId, agentCode, text.substring(i, end)));
        }
    }

    private void safeEmit(FluxSink<AgentEvent> sink, AtomicBoolean cancelled, AgentEvent event) {
        if (!cancelled.get() && !sink.isCancelled()) {
            sink.next(event);
        }
    }

    private void finalizeOnce(AtomicBoolean finalized,
                              FinalizeCallback callback,
                              AgentTraceService.RunContext runContext,
                              String effectiveSkillCode,
                              String content,
                              String status,
                              String fallbackContent,
                              String errorMessage) {
        if (!finalized.compareAndSet(false, true)) {
            return;
        }
        try {
            callback.onFinalize(effectiveSkillCode, content, status, fallbackContent, runContext.getTotalUsage());
        } catch (Exception ex) {
            log.error("回调保存聊天消息失败，runId={}, status={}", runContext.getRunId(), status, ex);
        }
        agentTraceService.finishRun(runContext, status, content, errorMessage);
    }

    private String buildUserPrompt(String question, String studyPlanContext, String errorBookContext) {
        boolean hasPlan = StringUtils.hasText(studyPlanContext);
        boolean hasError = StringUtils.hasText(errorBookContext);
        if (!hasPlan && !hasError) {
            return question;
        }
        StringBuilder sb = new StringBuilder();
        if (hasPlan) {
            sb.append("【当前学习计划上下文】\n").append(studyPlanContext.trim()).append("\n\n");
        }
        if (hasError) {
            sb.append("【当前错题本上下文】\n").append(errorBookContext.trim()).append("\n\n");
        }
        return sb.append("请结合上述上下文回答以下问题：\n").append(question).toString();
    }

    private String buildRevisionPrompt(String question, String draft, ReviewResult review) {
        StringBuilder sb = new StringBuilder();
        sb.append("你此前针对用户需求生成了第 1 轮回答，但未通过 Reviewer Agent 的代码审查（得分：")
                .append(review.safeScore()).append("/100）。\n\n");
        sb.append("【用户原始需求】\n").append(question).append("\n\n");
        sb.append("【你的第 1 轮初稿】\n").append(draft).append("\n\n");
        sb.append("【Reviewer 审查结论】\n").append(review.safeSummary()).append("\n");
        List<String> issues = review.safeIssues();
        if (!issues.isEmpty()) {
            sb.append("【发现的问题】\n");
            for (int i = 0; i < issues.size(); i++) {
                sb.append(i + 1).append(". ").append(issues.get(i)).append('\n');
            }
        }
        if (StringUtils.hasText(review.safeFixGuidance())) {
            sb.append("【修改指引】\n").append(review.safeFixGuidance()).append("\n");
        }
        sb.append("\n请针对以上全部问题完成修复，直接输出完整、高质量的最终回答（不要解释审查过程）。");
        return sb.toString();
    }

    private String extractText(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return "";
        }
        String text = response.getResult().getOutput().getText();
        return text == null ? "" : text;
    }

    private List<Message> readMemoryQuietly(String memoryId) {
        if (chatMemory == null || !StringUtils.hasText(memoryId)) {
            return List.of();
        }
        try {
            List<Message> messages = chatMemory.get(memoryId);
            return messages == null ? List.of() : messages;
        } catch (Exception ex) {
            log.debug("读取对话记忆失败，memoryId={}：{}", memoryId, ex.getMessage());
            return List.of();
        }
    }

    private void saveMemoryQuietly(String memoryId, String question, String approvedAnswer) {
        if (chatMemory == null || !StringUtils.hasText(memoryId) || !StringUtils.hasText(approvedAnswer)) {
            return;
        }
        try {
            chatMemory.add(memoryId, List.of(new UserMessage(question), new AssistantMessage(approvedAnswer)));
        } catch (Exception ex) {
            log.debug("写入对话记忆失败，memoryId={}：{}", memoryId, ex.getMessage());
        }
    }

    private record StreamOutcome(String text, TokenUsage usage) {
    }

    public record OrchestrationRequest(
            Long userId,
            Long conversationId,
            Long assistantMessageId,
            String memoryId,
            String requestedSkillCode,
            String question,
            String studyPlanContext,
            String errorBookContext
    ) {
    }

    @FunctionalInterface
    public interface FinalizeCallback {
        void onFinalize(String effectiveSkillCode, String content, String status, String fallbackContent, TokenUsage totalUsage);
    }
}
