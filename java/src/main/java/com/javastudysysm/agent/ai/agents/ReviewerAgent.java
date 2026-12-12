package com.javastudysysm.agent.ai.agents;

import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 代码审查 Agent：对 Coder Agent 生成的代码方案进行独立质量审查。
 * 若审查调用异常，自动降级为“放行初稿”，确保主流程稳健。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewerAgent {

    private final ModelRouter modelRouter;
    private final SkillLoader skillLoader;

    public ReviewOutcome review(String originalQuestion, String codeMode, String coderDraft, int round) {
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(AgentRole.REVIEWER);
        long startMs = System.currentTimeMillis();
        try {
            String userPrompt = "任务类型：code-" + codeMode + "（第 " + round + " 轮审查）\n\n"
                    + "【用户原始需求】\n" + originalQuestion + "\n\n"
                    + "【Coder Agent 生成的初稿】\n" + coderDraft + "\n\n"
                    + "请按规则完成审查并输出结构化 JSON。";

            ResponseEntity<ChatResponse, ReviewResult> response = resolved.taskClient().prompt()
                    .system(skillLoader.getPrompt("reviewer"))
                    .user(userPrompt)
                    .call()
                    .responseEntity(ReviewResult.class);

            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            TokenUsage usage = TokenUsage.from(response.response());
            ReviewResult raw = response.entity();
            ReviewResult normalized = raw == null
                    ? new ReviewResult(true, 85, "审查返回为空，默认放行", List.of(), "")
                    : new ReviewResult(raw.isPassed(), raw.safeScore(), raw.safeSummary(), raw.safeIssues(), raw.safeFixGuidance());
            return new ReviewOutcome(normalized, resolved, usage, latencyMs, false);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            log.warn("Reviewer Agent 审查失败，已自动降级放行初稿：{}", ex.getMessage());
            ReviewResult fallback = new ReviewResult(
                    true, 80, "审查服务暂不可用，已自动放行初稿", List.of(), ""
            );
            return new ReviewOutcome(fallback, resolved, TokenUsage.ZERO, latencyMs, true);
        }
    }

    public record ReviewOutcome(
            ReviewResult result,
            ModelRouter.ResolvedModel resolvedModel,
            TokenUsage usage,
            long latencyMs,
            boolean degraded
    ) {
    }
}
