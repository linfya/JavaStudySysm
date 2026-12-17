package com.javastudysysm.agent.ai.agents;

import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.service.LearnerMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

/**
 * 异步学习画像 Agent（Profiler）：在对话完成后于后台静默提取涉及的 Java 知识点并更新掌握度，
 * 不阻塞主对话响应，同时完整记录到运行追踪表中供前端“运行回放”查看。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfilerAgent {

    public static final String WORKFLOW_PROFILE_UPDATE = "PROFILE_UPDATE";

    private final ModelRouter modelRouter;
    private final SkillLoader skillLoader;
    private final LearnerMasteryService learnerMasteryService;
    private final AgentTraceService agentTraceService;
    @Qualifier("agentAsyncExecutor")
    private final AsyncTaskExecutor taskExecutor;

    public void profileConversationAsync(Long userId, Long conversationId, String question, String assistantAnswer) {
        if (userId == null || !StringUtils.hasText(question) || !StringUtils.hasText(assistantAnswer)) {
            return;
        }
        taskExecutor.execute(() -> runProfileUpdate(userId, conversationId, question, assistantAnswer));
    }

    void runProfileUpdate(Long userId, Long conversationId, String question, String assistantAnswer) {
        AgentTraceService.RunContext runCtx = agentTraceService.startRun(
                userId, conversationId, WORKFLOW_PROFILE_UPDATE, "画像评估：" + abbreviate(question, 80)
        );
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(AgentRole.PROFILER);
        long startMs = System.currentTimeMillis();
        try {
            String userPrompt = "【用户提问】\n" + abbreviate(question, 600) + "\n\n"
                    + "【AI 回答摘要】\n" + abbreviate(assistantAnswer, 900) + "\n\n"
                    + "请提取涉及的 Java 知识点掌握度变化观测。";

            ResponseEntity<ChatResponse, ProfileAssessment> response = resolved.taskClient().prompt()
                    .system(skillLoader.getPrompt("profiler"))
                    .user(userPrompt)
                    .call()
                    .responseEntity(ProfileAssessment.class);

            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            TokenUsage usage = TokenUsage.from(response.response());
            ProfileAssessment assessment = response.entity();
            List<MasteryObservation> observations = assessment != null && assessment.observations() != null
                    ? assessment.observations()
                    : List.of();

            int applied = 0;
            for (MasteryObservation obs : observations) {
                if (obs == null || !StringUtils.hasText(obs.knowledgeCode())) {
                    continue;
                }
                double delta = obs.delta() != null ? obs.delta() : (Boolean.TRUE.equals(obs.positive()) ? 0.05 : -0.05);
                learnerMasteryService.applyObservation(
                        userId, obs.knowledgeCode(), delta, Boolean.TRUE.equals(obs.positive()), obs.summary()
                );
                applied++;
                if (applied >= 3) {
                    break;
                }
            }

            String summary = applied > 0
                    ? "已更新 " + applied + " 个知识点掌握度"
                    : "本次交互未涉及需要更新的 Java 知识点";
            agentTraceService.recordModelStep(
                    runCtx, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                    abbreviate(question, 200), summary,
                    Map.of("appliedCount", applied), usage, latencyMs
            );
            agentTraceService.finishRun(runCtx, AgentTraceService.STATUS_COMPLETED, summary, null);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            log.debug("异步 Profiler Agent 评估跳过：{}", ex.getMessage());
            agentTraceService.recordModelStep(
                    runCtx, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_FAILED,
                    abbreviate(question, 200), "异步画像评估跳过", null, TokenUsage.ZERO, latencyMs
            );
            agentTraceService.finishRun(runCtx, AgentTraceService.STATUS_FAILED, null, ex.getMessage());
        }
    }

    private String abbreviate(String text, int max) {
        if (!StringUtils.hasText(text)) {
            return "";
        }
        String normalized = text.trim();
        return normalized.length() <= max ? normalized : normalized.substring(0, max) + "...";
    }

    public record ProfileAssessment(List<MasteryObservation> observations) {
    }

    public record MasteryObservation(
            String knowledgeCode,
            Double delta,
            Boolean positive,
            String summary
    ) {
    }
}
