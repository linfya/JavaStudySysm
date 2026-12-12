package com.javastudysysm.agent.ai.agents;

import com.javastudysysm.agent.ai.model.AgentRole;
import org.springframework.util.StringUtils;

/**
 * Router Agent 输出的结构化路由决策。
 */
public record RouteDecision(
        Intent intent,
        String codeMode,
        Boolean needsReview,
        String reason,
        String rewrittenQuery
) {

    public enum Intent {
        TUTOR,
        CODE,
        PLAN,
        EXERCISE
    }

    public Intent safeIntent() {
        return intent == null ? Intent.TUTOR : intent;
    }

    public String safeCodeMode() {
        if (safeIntent() != Intent.CODE) {
            return null;
        }
        if (!StringUtils.hasText(codeMode)) {
            return "generate";
        }
        return switch (codeMode.trim().toLowerCase()) {
            case "fix", "optimize", "generate" -> codeMode.trim().toLowerCase();
            default -> "generate";
        };
    }

    public boolean shouldReview() {
        return safeIntent() == Intent.CODE && Boolean.TRUE.equals(needsReview);
    }

    public String safeReason() {
        return StringUtils.hasText(reason) ? reason.trim() : "已分配至最合适的专家智能体处理";
    }

    public AgentRole resolveTargetRole() {
        return switch (safeIntent()) {
            case CODE -> AgentRole.CODER;
            case PLAN -> AgentRole.PLANNER;
            case EXERCISE -> AgentRole.EXAMINER;
            case TUTOR -> AgentRole.TUTOR;
        };
    }

    public String resolveSkillCode() {
        return switch (safeIntent()) {
            case CODE -> "code-" + safeCodeMode();
            case PLAN -> "planner-chat";
            case EXERCISE -> "examiner-chat";
            case TUTOR -> "java-tutor";
        };
    }
}
