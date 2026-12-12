package com.javastudysysm.agent.ai.agents;

import org.springframework.util.StringUtils;

import java.util.List;

/**
 * Reviewer Agent 输出的结构化代码审查结果。
 */
public record ReviewResult(
        Boolean passed,
        Integer score,
        String summary,
        List<String> issues,
        String fixGuidance
) {

    public boolean isPassed() {
        if (passed != null) {
            return passed;
        }
        return safeScore() >= 80;
    }

    public int safeScore() {
        if (score == null) {
            return Boolean.TRUE.equals(passed) ? 85 : 65;
        }
        return Math.max(0, Math.min(100, score));
    }

    public String safeSummary() {
        if (StringUtils.hasText(summary)) {
            return summary.trim();
        }
        return isPassed() ? "代码结构清晰，未发现明显缺陷，审查通过" : "发现可修复的代码问题，建议打回重写";
    }

    public List<String> safeIssues() {
        if (issues == null) {
            return List.of();
        }
        return issues.stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .limit(5)
                .toList();
    }

    public String safeFixGuidance() {
        return StringUtils.hasText(fixGuidance) ? fixGuidance.trim() : "";
    }
}
