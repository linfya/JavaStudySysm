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
import org.springframework.util.StringUtils;

/**
 * 总控路由 Agent：
 * <ul>
 *     <li>当用户处于智能模式（{@code auto} 或未指定）时，调用轻快模型进行结构化意图识别；</li>
 *     <li>当用户手动指定了具体专家技能时，直接走确定性快速路由，省去一次模型往返。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RouterAgent {

    public static final String AUTO_SKILL_CODE = "auto";

    private final ModelRouter modelRouter;
    private final SkillLoader skillLoader;

    public RoutingOutcome route(String requestedSkillCode,
                                String question,
                                String studyPlanContext,
                                String errorBookContext) {
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(AgentRole.ROUTER);

        // 手动指定了非 auto 的专家技能 -> 确定性直达
        String normalized = StringUtils.hasText(requestedSkillCode) ? requestedSkillCode.trim() : AUTO_SKILL_CODE;
        if (!AUTO_SKILL_CODE.equalsIgnoreCase(normalized)) {
            RouteDecision manualDecision = buildManualDecision(normalized, question);
            return new RoutingOutcome(manualDecision, resolved, TokenUsage.ZERO, 0L, false);
        }

        long startMs = System.currentTimeMillis();
        try {
            StringBuilder userPrompt = new StringBuilder();
            if (StringUtils.hasText(studyPlanContext)) {
                userPrompt.append("【附带学习计划上下文】已提供\n");
            }
            if (StringUtils.hasText(errorBookContext)) {
                userPrompt.append("【附带错题本上下文】已提供\n");
            }
            userPrompt.append("用户输入：\n").append(question);

            ResponseEntity<ChatResponse, RouteDecision> response = resolved.taskClient().prompt()
                    .system(skillLoader.getPrompt("router"))
                    .user(userPrompt.toString())
                    .call()
                    .responseEntity(RouteDecision.class);

            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            TokenUsage usage = TokenUsage.from(response.response());
            RouteDecision decision = normalizeDecision(response.entity(), question);
            return new RoutingOutcome(decision, resolved, usage, latencyMs, true);
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - startMs);
            log.warn("Router Agent 意图识别失败，降级路由到 Java 导师 Agent：{}", ex.getMessage());
            RouteDecision fallback = new RouteDecision(
                    RouteDecision.Intent.TUTOR, null, false,
                    "路由模型异常，已自动回退至 Java 导师处理", question
            );
            return new RoutingOutcome(fallback, resolved, TokenUsage.ZERO, latencyMs, true);
        }
    }

    private RouteDecision buildManualDecision(String skillCode, String question) {
        return switch (skillCode) {
            case "code-generate" -> new RouteDecision(
                    RouteDecision.Intent.CODE, "generate", true,
                    "用户指定「代码生成」专家（自动开启 Reviewer 质量审查）", question);
            case "code-fix" -> new RouteDecision(
                    RouteDecision.Intent.CODE, "fix", true,
                    "用户指定「代码纠错」专家（自动开启 Reviewer 质量审查）", question);
            case "code-optimize" -> new RouteDecision(
                    RouteDecision.Intent.CODE, "optimize", true,
                    "用户指定「代码优化」专家（自动开启 Reviewer 质量审查）", question);
            case "planner-chat" -> new RouteDecision(
                    RouteDecision.Intent.PLAN, null, false,
                    "用户指定「学习规划」专家", question);
            case "examiner-chat" -> new RouteDecision(
                    RouteDecision.Intent.EXERCISE, null, false,
                    "用户指定「出题自测」专家", question);
            default -> new RouteDecision(
                    RouteDecision.Intent.TUTOR, null, false,
                    "用户指定「Java 导学」专家", question);
        };
    }

    private RouteDecision normalizeDecision(RouteDecision raw, String originalQuestion) {
        if (raw == null) {
            return new RouteDecision(RouteDecision.Intent.TUTOR, null, false, "默认分配至 Java 导师", originalQuestion);
        }
        RouteDecision.Intent intent = raw.safeIntent();
        String codeMode = raw.safeCodeMode();
        boolean needsReview = intent == RouteDecision.Intent.CODE && Boolean.TRUE.equals(raw.needsReview());
        String rewritten = StringUtils.hasText(raw.rewrittenQuery()) ? raw.rewrittenQuery().trim() : originalQuestion;
        return new RouteDecision(intent, codeMode, needsReview, raw.safeReason(), rewritten);
    }

    public record RoutingOutcome(
            RouteDecision decision,
            ModelRouter.ResolvedModel resolvedModel,
            TokenUsage usage,
            long latencyMs,
            boolean llmRouted
    ) {
    }
}
