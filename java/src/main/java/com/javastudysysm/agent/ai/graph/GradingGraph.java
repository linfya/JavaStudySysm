package com.javastudysysm.agent.ai.graph;

import com.alibaba.cloud.ai.graph.CompiledGraph;
import com.alibaba.cloud.ai.graph.KeyStrategy;
import com.alibaba.cloud.ai.graph.KeyStrategyFactory;
import com.alibaba.cloud.ai.graph.OverAllState;
import com.alibaba.cloud.ai.graph.StateGraph;
import com.alibaba.cloud.ai.graph.action.AsyncEdgeAction;
import com.alibaba.cloud.ai.graph.action.AsyncNodeAction;
import com.alibaba.cloud.ai.graph.state.strategy.ReplaceStrategy;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.sandbox.DockerJavaSandbox;
import com.javastudysysm.agent.ai.sandbox.SandboxRunResult;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 基于 Spring AI Alibaba {@link StateGraph} 编排的 Java 编程题批改闭环工作流。
 * <p>
 * 节点流转：
 * {@code START → sandboxRun(Docker 安全编译运行) → examinerGrade(Examiner 结合真实运行结果批改)}
 * {@code → [未通过: diagnoseWeakness(归因并标记自动收入错题本) → END | 通过: END]}
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GradingGraph {

    private static final String KEY_SANDBOX_JSON = "sandboxJson";
    private static final String KEY_EVAL_JSON = "evalJson";
    private static final String KEY_CORRECT = "correct";
    private static final String KEY_DIAGNOSIS_NOTE = "diagnosisNote";

    private final DockerJavaSandbox dockerJavaSandbox;
    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final ObjectMapper objectMapper;

    public GradingGraphOutput execute(Long userId, ExerciseQuestionEntity question, String answer) {
        String inputSummary = "题目 #" + question.getId() + "：" + safeText(question.getTitle());
        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                userId, null, AgentTraceService.WORKFLOW_EXERCISE_GRADING, inputSummary
        );
        ModelRouter.ResolvedModel examinerModel = modelRouter.resolve(AgentRole.EXAMINER);

        try {
            CompiledGraph compiled = buildGraph(runContext, examinerModel, question, answer);
            OverAllState finalState = compiled.invoke(Map.of()).orElseThrow();

            SandboxRunResult sandboxResult = parseJson(finalState.value(KEY_SANDBOX_JSON, ""), SandboxRunResult.class);
            if (sandboxResult == null) {
                sandboxResult = SandboxRunResult.skipped("沙箱未执行");
            }
            GradingEvaluation eval = parseJson(finalState.value(KEY_EVAL_JSON, ""), GradingEvaluation.class);
            if (eval == null) {
                eval = fallbackEvaluate(question, answer, sandboxResult);
            }
            String diagnosisNote = finalState.value(KEY_DIAGNOSIS_NOTE, "");

            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_COMPLETED,
                    "得分 " + eval.score() + "：" + eval.summary(), null);
            return new GradingGraphOutput(runContext.getRunId(), eval, sandboxResult, !eval.correct(), diagnosisNote);
        } catch (Exception ex) {
            log.warn("GradingGraph 执行异常，已降级批改，exerciseId={}：{}", question.getId(), ex.getMessage());
            SandboxRunResult skipped = SandboxRunResult.skipped("工作流异常降级");
            GradingEvaluation fallback = fallbackEvaluate(question, answer, skipped);
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_FAILED, fallback.summary(), ex.getMessage());
            return new GradingGraphOutput(runContext.getRunId(), fallback, skipped, !fallback.correct(), fallback.summary());
        }
    }

    private CompiledGraph buildGraph(AgentTraceService.RunContext runContext,
                                     ModelRouter.ResolvedModel examinerModel,
                                     ExerciseQuestionEntity question,
                                     String answer) throws Exception {
        KeyStrategyFactory keyStrategyFactory = () -> {
            Map<String, KeyStrategy> map = new HashMap<>();
            map.put(KEY_SANDBOX_JSON, new ReplaceStrategy());
            map.put(KEY_EVAL_JSON, new ReplaceStrategy());
            map.put(KEY_CORRECT, new ReplaceStrategy());
            map.put(KEY_DIAGNOSIS_NOTE, new ReplaceStrategy());
            return map;
        };

        StateGraph graph = new StateGraph("exercise-grading-graph", keyStrategyFactory);

        // 节点 1：Docker Java 代码安全沙箱真实编译运行
        graph.addNode("sandboxRun", AsyncNodeAction.node_async(state -> {
            SandboxRunResult result = dockerJavaSandbox.runJavaCode(answer, null);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("node", "sandboxRun");
            detail.put("executionMode", result.executionMode());
            detail.put("compiled", result.compiled());
            detail.put("success", result.success());
            detail.put("exitCode", result.exitCode());

            agentTraceService.recordModelStep(
                    runContext, examinerModel, AgentTraceService.STEP_TYPE_SANDBOX,
                    result.success() || !result.executed() ? AgentTraceService.STATUS_COMPLETED : AgentTraceService.STATUS_FAILED,
                    "编译并运行 Java 代码（" + result.executionMode() + "）",
                    result.summary(), detail, TokenUsage.ZERO, result.latencyMs()
            );

            return Map.of(KEY_SANDBOX_JSON, objectMapper.writeValueAsString(result));
        }));

        // 节点 2：Examiner Agent 结合真实沙箱输出打分点评
        graph.addNode("examinerGrade", AsyncNodeAction.node_async(state -> {
            SandboxRunResult sandbox = parseJson(state.value(KEY_SANDBOX_JSON, ""), SandboxRunResult.class);
            if (sandbox == null) {
                sandbox = SandboxRunResult.skipped("无沙箱结果");
            }
            long start = System.currentTimeMillis();
            GradingEvaluation eval;
            TokenUsage usage = TokenUsage.ZERO;
            String stepStatus = AgentTraceService.STATUS_COMPLETED;
            boolean fallbackUsed = false;

            try {
                ResponseEntity<ChatResponse, AiGradingPayload> response = examinerModel.taskClient().prompt()
                        .system(buildSystemPrompt())
                        .user(buildUserPrompt(question, answer, sandbox))
                        .call()
                        .responseEntity(AiGradingPayload.class);
                usage = TokenUsage.from(response.response());
                eval = normalizeAiPayload(response.entity(), question, sandbox);
            } catch (Exception ex) {
                log.warn("Examiner Agent 批改失败，回退结合沙箱结果的规则评分：{}", ex.getMessage());
                eval = fallbackEvaluate(question, answer, sandbox);
                stepStatus = AgentTraceService.STATUS_FAILED;
                fallbackUsed = true;
            }

            long latency = Math.max(0L, System.currentTimeMillis() - start);
            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("node", "examinerGrade");
            detail.put("exerciseId", question.getId());
            detail.put("score", eval.score());
            detail.put("correct", eval.correct());
            detail.put("fallbackRuleUsed", fallbackUsed);

            agentTraceService.recordModelStep(
                    runContext, examinerModel, AgentTraceService.STEP_TYPE_LLM, stepStatus,
                    "结合沙箱运行结果批改题目 #" + question.getId(),
                    "得分 " + eval.score() + "/100 · " + eval.summary(),
                    detail, usage, latency
            );

            Map<String, Object> updates = new LinkedHashMap<>();
            updates.put(KEY_EVAL_JSON, objectMapper.writeValueAsString(eval));
            updates.put(KEY_CORRECT, eval.correct());
            return updates;
        }));

        // 节点 3：错因归因与自动入错题本标记（仅批改未通过时走条件边进入）
        graph.addNode("diagnoseWeakness", AsyncNodeAction.node_async(state -> {
            long start = System.currentTimeMillis();
            SandboxRunResult sandbox = parseJson(state.value(KEY_SANDBOX_JSON, ""), SandboxRunResult.class);
            GradingEvaluation eval = parseJson(state.value(KEY_EVAL_JSON, ""), GradingEvaluation.class);

            String cause;
            if (sandbox != null && sandbox.executed() && !sandbox.compiled()) {
                cause = "存在 Java 编译错误，已自动加入错题本便于复盘语法问题";
            } else if (sandbox != null && sandbox.executed() && !sandbox.success()) {
                cause = "运行时抛出异常或超时，已自动加入错题本建议结合堆栈排查";
            } else {
                cause = "答案逻辑或边界条件未完全满足题意（" + (eval != null ? eval.score() : 0) + "分），已自动归入错题本";
            }

            long latency = Math.max(0L, System.currentTimeMillis() - start);
            agentTraceService.recordModelStep(
                    runContext, examinerModel, AgentTraceService.STEP_TYPE_GRAPH_NODE, AgentTraceService.STATUS_COMPLETED,
                    "错因归因与错题本闭环", cause,
                    Map.of("node", "diagnoseWeakness", "autoErrorBook", true, "categoryCode", safeText(question.getCategoryCode())),
                    TokenUsage.ZERO, latency
            );
            return Map.of(KEY_DIAGNOSIS_NOTE, cause);
        }));

        graph.addEdge(StateGraph.START, "sandboxRun");
        graph.addEdge("sandboxRun", "examinerGrade");
        graph.addConditionalEdges(
                "examinerGrade",
                AsyncEdgeAction.edge_async(state ->
                        Boolean.TRUE.equals(state.value(KEY_CORRECT, Boolean.FALSE)) ? "correct" : "wrong"),
                Map.of("correct", StateGraph.END, "wrong", "diagnoseWeakness")
        );
        graph.addEdge("diagnoseWeakness", StateGraph.END);

        return graph.compile();
    }

    private String buildSystemPrompt() {
        return "你是严谨的 Java 编程题批改专家（Examiner Agent）。"
                + "你会同时收到题目、参考答案、用户代码以及 Docker/JDK 沙箱的真实编译运行结果。"
                + "请优先以真实编译运行结果为客观依据：若代码编译失败或运行时崩溃，correct 必须为 false 且 score 不应超过 55 分。"
                + "只返回结构化 JSON，字段固定为：correct、score、summary、feedbackMarkdown、referenceAnswerMarkdown、suggestions。";
    }

    private String buildUserPrompt(ExerciseQuestionEntity question, String answer, SandboxRunResult sandbox) {
        StringBuilder sb = new StringBuilder();
        sb.append("题目 ID：").append(question.getId()).append('\n')
                .append("题目标题：").append(safeText(question.getTitle())).append('\n')
                .append("分类/难度：").append(safeText(question.getCategoryCode())).append(" / ").append(safeText(question.getDifficulty())).append('\n')
                .append("题目内容：\n").append(safeText(question.getPrompt())).append("\n\n")
                .append("参考答案：\n").append(safeText(question.getReferenceAnswer())).append("\n\n")
                .append("题目解析：\n").append(safeText(question.getAnalysis())).append("\n\n")
                .append("【沙箱真实编译运行结果】\n")
                .append("- 执行模式：").append(sandbox.executionMode()).append('\n')
                .append("- 是否编译通过：").append(sandbox.compiled()).append('\n')
                .append("- 是否运行成功：").append(sandbox.success()).append("（退出码：").append(sandbox.exitCode()).append("，耗时：").append(sandbox.latencyMs()).append("ms）\n")
                .append("- 标准输出 stdout：\n").append(StringUtils.hasText(sandbox.stdout()) ? sandbox.stdout() : "（无输出）").append('\n')
                .append("- 错误输出 stderr：\n").append(StringUtils.hasText(sandbox.stderr()) ? sandbox.stderr() : "（无错误）").append("\n\n")
                .append("【用户提交代码】\n").append(answer).append("\n\n")
                .append("请用中文给出客观评分与可执行的 Markdown 改进建议。");
        return sb.toString();
    }

    private GradingEvaluation normalizeAiPayload(AiGradingPayload raw, ExerciseQuestionEntity question, SandboxRunResult sandbox) {
        if (raw == null) {
            return fallbackEvaluate(question, "", sandbox);
        }
        int score = raw.score() == null ? 0 : Math.max(0, Math.min(100, raw.score()));
        // 沙箱明确编译失败时，强制校正评分上限与通过标记，避免模型幻觉给高分
        if (sandbox.executed() && !sandbox.compiled()) {
            score = Math.min(score, 45);
        }
        boolean correct = raw.correct() != null ? raw.correct() : score >= 75;
        if (sandbox.executed() && !sandbox.compiled()) {
            correct = false;
        }
        String summary = StringUtils.hasText(raw.summary())
                ? raw.summary().trim()
                : (correct ? "代码编译运行通过，解答符合题意。" : "代码尚未完全通过验证，请结合反馈修正。");
        List<String> suggestions = raw.suggestions() == null ? List.of() : raw.suggestions().stream()
                .filter(StringUtils::hasText)
                .map(String::trim)
                .limit(5)
                .toList();
        if (suggestions.isEmpty()) {
            suggestions = List.of(correct ? "可以继续优化代码可读性与边界条件处理。" : "请先修复编译/运行问题，再核对题目要求。");
        }
        String feedback = StringUtils.hasText(raw.feedbackMarkdown())
                ? raw.feedbackMarkdown().trim()
                : buildSimpleFeedback(score, summary, suggestions, question);
        String refMd = StringUtils.hasText(raw.referenceAnswerMarkdown())
                ? raw.referenceAnswerMarkdown().trim()
                : buildReferenceMarkdown(question);
        return new GradingEvaluation(correct, score, summary, feedback, refMd, suggestions);
    }

    private GradingEvaluation fallbackEvaluate(ExerciseQuestionEntity question, String answer, SandboxRunResult sandbox) {
        String lower = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
        int score = 20;
        List<String> suggestions = new ArrayList<>();

        if (sandbox.executed()) {
            if (sandbox.compiled()) {
                score += 35;
            } else {
                suggestions.add("代码存在编译错误，请根据沙箱报错信息修正语法");
            }
            if (sandbox.success()) {
                score += 30;
            } else if (sandbox.compiled()) {
                suggestions.add("程序运行异常或超时，请排查空指针、越界或循环条件");
            }
        } else {
            if (lower.contains("class ")) {
                score += 25;
            }
            if (lower.contains("public static void main")) {
                score += 25;
            }
        }
        if (lower.contains("system.out.print") || lower.contains("return ")) {
            score += 10;
        }
        score = Math.max(0, Math.min(100, score));
        boolean correct = sandbox.executed() ? (sandbox.compiled() && sandbox.success() && score >= 75) : score >= 75;
        String summary = correct ? "沙箱编译运行通过，基础实现完整。" : "答案暂未完全通过验证，请参考建议完善。";
        if (suggestions.isEmpty()) {
            suggestions.add("建议对照参考答案检查输出格式与边界条件。");
        }
        return new GradingEvaluation(
                correct, score, summary,
                buildSimpleFeedback(score, summary, suggestions, question),
                buildReferenceMarkdown(question),
                suggestions
        );
    }

    private String buildSimpleFeedback(int score, String summary, List<String> suggestions, ExerciseQuestionEntity question) {
        StringBuilder sb = new StringBuilder();
        sb.append("### 综合批改结果\n")
                .append("- 综合得分：**").append(score).append("/100**\n")
                .append("- 结论：").append(summary).append("\n\n")
                .append("### 改进建议\n");
        for (String item : suggestions) {
            sb.append("- ").append(item).append('\n');
        }
        if (StringUtils.hasText(question.getAnalysis())) {
            sb.append("\n### 题目解析\n").append(question.getAnalysis().trim());
        }
        return sb.toString();
    }

    private String buildReferenceMarkdown(ExerciseQuestionEntity question) {
        StringBuilder sb = new StringBuilder();
        if (StringUtils.hasText(question.getReferenceAnswer())) {
            sb.append("```java\n").append(question.getReferenceAnswer().trim()).append("\n```");
        }
        if (StringUtils.hasText(question.getAnalysis())) {
            if (sb.length() > 0) {
                sb.append("\n\n");
            }
            sb.append("### 解析说明\n").append(question.getAnalysis().trim());
        }
        return sb.length() > 0 ? sb.toString() : "暂无参考答案";
    }

    private <T> T parseJson(String json, Class<T> clazz) {
        if (!StringUtils.hasText(json)) {
            return null;
        }
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception ex) {
            return null;
        }
    }

    private String safeText(String value) {
        return StringUtils.hasText(value) ? value.trim() : "无";
    }

    public record GradingGraphOutput(
            String runId,
            GradingEvaluation evaluation,
            SandboxRunResult sandboxResult,
            boolean shouldAddErrorBook,
            String diagnosisNote
    ) {
    }

    public record GradingEvaluation(
            boolean correct,
            int score,
            String summary,
            String feedbackMarkdown,
            String referenceAnswerMarkdown,
            List<String> suggestions
    ) {
    }

    private record AiGradingPayload(
            Boolean correct,
            Integer score,
            String summary,
            String feedbackMarkdown,
            String referenceAnswerMarkdown,
            List<String> suggestions
    ) {
    }
}
