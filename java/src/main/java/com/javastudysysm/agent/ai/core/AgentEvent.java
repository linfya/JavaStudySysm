package com.javastudysysm.agent.ai.core;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.javastudysysm.agent.ai.model.ModelRouter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 多 Agent 协同流式事件协议。
 * <p>
 * 前端通过 SSE 接收该结构，可实时渲染“哪个 Agent 正在运行、由哪个模型厂商驱动、调用了哪些工具、耗时与 Token 消耗”的时间线面板。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AgentEvent(
        String type,
        String runId,
        Long conversationId,
        String agent,
        String agentName,
        String provider,
        String model,
        String content,
        Long latencyMs,
        Map<String, Object> data,
        long timestamp
) {

    public static final String TYPE_RUN_START = "run_start";
    public static final String TYPE_AGENT_START = "agent_start";
    public static final String TYPE_TOOL_CALL = "tool_call";
    public static final String TYPE_TOOL_RESULT = "tool_result";
    public static final String TYPE_TOKEN = "token";
    public static final String TYPE_AGENT_END = "agent_end";
    public static final String TYPE_RUN_END = "run_end";
    public static final String TYPE_ERROR = "error";

    public static AgentEvent runStart(String runId, Long conversationId, String workflow, Map<String, Object> extra) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("workflow", workflow);
        if (extra != null) {
            payload.putAll(extra);
        }
        return new AgentEvent(
                TYPE_RUN_START, runId, conversationId,
                null, null, null, null,
                null, null, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent agentStart(String runId, Long conversationId, ModelRouter.ResolvedModel resolved, String summary) {
        return agentStart(runId, conversationId, resolved, summary, null);
    }

    public static AgentEvent agentStart(String runId, Long conversationId, ModelRouter.ResolvedModel resolved,
                                        String summary, Map<String, Object> extra) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerDisplayName", resolved.providerDisplayName());
        payload.put("fallbackUsed", resolved.fallbackUsed());
        if (extra != null) {
            payload.putAll(extra);
        }
        return new AgentEvent(
                TYPE_AGENT_START, runId, conversationId,
                resolved.role().code(), resolved.role().displayName(),
                resolved.provider(), resolved.model(),
                summary, null, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent toolCall(String runId, Long conversationId, String agent, String agentName,
                                      String toolName, Map<String, Object> args) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tool", toolName);
        if (args != null) {
            payload.put("args", args);
        }
        return new AgentEvent(
                TYPE_TOOL_CALL, runId, conversationId,
                agent, agentName, null, null,
                "调用工具：" + toolName, null, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent toolResult(String runId, Long conversationId, String agent, String agentName,
                                        String toolName, String resultSummary, long latencyMs) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tool", toolName);
        return new AgentEvent(
                TYPE_TOOL_RESULT, runId, conversationId,
                agent, agentName, null, null,
                resultSummary, latencyMs, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent token(String runId, Long conversationId, String agent, String delta) {
        return new AgentEvent(
                TYPE_TOKEN, runId, conversationId,
                agent, null, null, null,
                delta, null, null, System.currentTimeMillis()
        );
    }

    public static AgentEvent agentEnd(String runId, Long conversationId, ModelRouter.ResolvedModel resolved,
                                      String summary, long latencyMs, TokenUsage usage) {
        return agentEnd(runId, conversationId, resolved, summary, latencyMs, usage, null);
    }

    public static AgentEvent agentEnd(String runId, Long conversationId, ModelRouter.ResolvedModel resolved,
                                      String summary, long latencyMs, TokenUsage usage, Map<String, Object> extra) {
        Map<String, Object> payload = new LinkedHashMap<>();
        if (usage != null) {
            payload.putAll(usage.toMap());
        }
        payload.put("providerDisplayName", resolved.providerDisplayName());
        payload.put("fallbackUsed", resolved.fallbackUsed());
        if (extra != null) {
            payload.putAll(extra);
        }
        return new AgentEvent(
                TYPE_AGENT_END, runId, conversationId,
                resolved.role().code(), resolved.role().displayName(),
                resolved.provider(), resolved.model(),
                summary, latencyMs, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent runEnd(String runId, Long conversationId, String status, long totalLatencyMs, TokenUsage usage) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("status", status);
        if (usage != null) {
            payload.putAll(usage.toMap());
        }
        return new AgentEvent(
                TYPE_RUN_END, runId, conversationId,
                null, null, null, null,
                null, totalLatencyMs, payload, System.currentTimeMillis()
        );
    }

    public static AgentEvent error(String runId, Long conversationId, String agent, String message) {
        return new AgentEvent(
                TYPE_ERROR, runId, conversationId,
                agent, null, null, null,
                message, null, null, System.currentTimeMillis()
        );
    }
}
