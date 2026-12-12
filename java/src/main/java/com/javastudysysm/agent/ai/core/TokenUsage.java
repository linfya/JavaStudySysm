package com.javastudysysm.agent.ai.core;

import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 统一的 Token 用量统计值对象。
 */
public record TokenUsage(int promptTokens, int completionTokens, int totalTokens) {

    public static final TokenUsage ZERO = new TokenUsage(0, 0, 0);

    public static TokenUsage of(Integer promptTokens, Integer completionTokens, Integer totalTokens) {
        int prompt = promptTokens != null && promptTokens > 0 ? promptTokens : 0;
        int completion = completionTokens != null && completionTokens > 0 ? completionTokens : 0;
        int total = totalTokens != null && totalTokens > 0 ? totalTokens : prompt + completion;
        return new TokenUsage(prompt, completion, total);
    }

    public static TokenUsage from(ChatResponse response) {
        if (response == null || response.getMetadata() == null) {
            return ZERO;
        }
        return from(response.getMetadata().getUsage());
    }

    public static TokenUsage from(Usage usage) {
        if (usage == null) {
            return ZERO;
        }
        return of(usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
    }

    public TokenUsage plus(TokenUsage other) {
        if (other == null) {
            return this;
        }
        return new TokenUsage(
                this.promptTokens + other.promptTokens,
                this.completionTokens + other.completionTokens,
                this.totalTokens + other.totalTokens
        );
    }

    public boolean isPositive() {
        return totalTokens > 0 || promptTokens > 0 || completionTokens > 0;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("promptTokens", promptTokens);
        map.put("completionTokens", completionTokens);
        map.put("totalTokens", totalTokens);
        return map;
    }
}
