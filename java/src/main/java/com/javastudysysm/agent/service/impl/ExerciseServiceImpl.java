package com.javastudysysm.agent.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.dto.study.ExerciseEvaluationResponse;
import com.javastudysysm.agent.dto.study.ExerciseMetaResponse;
import com.javastudysysm.agent.dto.study.ExerciseQuestionResponse;
import com.javastudysysm.agent.dto.study.ExerciseSubmitRequest;
import com.javastudysysm.agent.dto.study.SelectOptionResponse;
import com.javastudysysm.agent.entity.ErrorBookItemEntity;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import com.javastudysysm.agent.entity.ExerciseSubmissionEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseQuestionMapper;
import com.javastudysysm.agent.mapper.ExerciseSubmissionMapper;
import com.javastudysysm.agent.service.ExerciseService;
import com.javastudysysm.agent.service.LearnerMasteryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ResponseEntity;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExerciseServiceImpl implements ExerciseService {

    private static final String QUESTION_TYPE = "Java 编程题";
    private static final String LANGUAGE = "java";
    private static final Pattern JAVA_IDENTIFIER_PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final List<SelectOptionResponse> DEFAULT_DIFFICULTIES = List.of(
            new SelectOptionResponse("简单", "easy"),
            new SelectOptionResponse("中等", "medium"),
            new SelectOptionResponse("困难", "hard")
    );

    private final ExerciseQuestionMapper exerciseQuestionMapper;
    private final ExerciseSubmissionMapper exerciseSubmissionMapper;
    private final ErrorBookItemMapper errorBookItemMapper;
    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final LearnerMasteryService learnerMasteryService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public ExerciseMetaResponse getExerciseMeta() {
        List<ExerciseQuestionEntity> questions = exerciseQuestionMapper.findAllEnabled();
        Set<String> categories = new TreeSet<>();
        for (ExerciseQuestionEntity question : questions) {
            if (StringUtils.hasText(question.getCategoryCode())) {
                categories.add(question.getCategoryCode().trim());
            }
        }
        List<SelectOptionResponse> categoryOptions = categories.stream()
                .map(code -> SelectOptionResponse.builder()
                        .label(resolveCategoryLabel(code))
                        .value(code)
                        .build())
                .toList();
        return ExerciseMetaResponse.builder()
                .categories(categoryOptions)
                .difficulties(DEFAULT_DIFFICULTIES)
                .build();
    }

    @Override
    public ExerciseQuestionResponse getNextExercise(Long userId, String categoryCode, String difficultyCode) {
        List<ExerciseQuestionEntity> questions = exerciseQuestionMapper.findEnabledByFilters(normalizeOptionalText(categoryCode), normalizeOptionalText(difficultyCode));
        if (questions.isEmpty()) {
            return null;
        }
        ExerciseQuestionEntity selected = selectQuestionForUser(questions, userId);
        return toQuestionResponse(selected);
    }

    @Override
    public ExerciseEvaluationResponse submitExercise(Long userId, Long exerciseId, ExerciseSubmitRequest request) {
        ExerciseQuestionEntity question = exerciseQuestionMapper.selectEnabledById(exerciseId);
        if (question == null) {
            throw new BusinessException("练习题不存在");
        }
        String answer = normalizeRequiredText(request.getAnswer(), "答案不能为空");

        // AI 批改在事务外执行，避免长耗时请求占用数据库连接
        EvaluationResult evaluationResult = evaluateAnswer(userId, question, answer);

        ExerciseSubmissionEntity submission = transactionTemplate.execute(status -> {
            ExerciseSubmissionEntity entity = new ExerciseSubmissionEntity();
            entity.setUserId(userId);
            entity.setExerciseId(exerciseId);
            entity.setAnswerText(answer);
            entity.setScore(evaluationResult.score());
            entity.setIsCorrect(evaluationResult.correct());
            entity.setCommentText(evaluationResult.summary());
            entity.setExplanationText(evaluationResult.feedbackMarkdown());
            entity.setSuggestionsJson(writeSuggestions(evaluationResult.suggestions()));
            entity.setSubmittedAt(LocalDateTime.now());
            if (exerciseSubmissionMapper.insert(entity) != 1 || entity.getId() == null) {
                throw new BusinessException("提交练习失败");
            }
            return entity;
        });
        if (submission == null) {
            throw new BusinessException("提交练习失败");
        }

        // 同步更新学习者对应知识点的掌握度与遗忘曲线复习时间
        learnerMasteryService.recordExerciseOutcome(
                userId, question.getCategoryCode(), question.getTitle(),
                evaluationResult.score(), evaluationResult.correct()
        );

        ErrorBookItemEntity errorBookItem = errorBookItemMapper.selectBySubmissionIdAndUserId(submission.getId(), userId);
        return ExerciseEvaluationResponse.builder()
                .submissionId(submission.getId())
                .correct(evaluationResult.correct())
                .score(evaluationResult.score())
                .summary(evaluationResult.summary())
                .feedbackMarkdown(evaluationResult.feedbackMarkdown())
                .referenceAnswerMarkdown(evaluationResult.referenceAnswerMarkdown())
                .addedToErrorBook(errorBookItem != null)
                .errorBookItemId(errorBookItem == null ? null : errorBookItem.getId())
                .build();
    }

    private ExerciseQuestionEntity selectQuestionForUser(List<ExerciseQuestionEntity> questions, Long userId) {
        Map<Long, Integer> submissionCount = new LinkedHashMap<>();
        for (ExerciseSubmissionMapper.ExerciseSubmissionCount item : exerciseSubmissionMapper.countGroupByExerciseId(userId)) {
            if (item != null && item.exerciseId() != null) {
                submissionCount.put(item.exerciseId(), item.submissionCount() == null ? 0 : item.submissionCount());
            }
        }
        return questions.stream()
                .min((left, right) -> {
                    int leftCount = submissionCount.getOrDefault(left.getId(), 0);
                    int rightCount = submissionCount.getOrDefault(right.getId(), 0);
                    if (leftCount != rightCount) {
                        return Integer.compare(leftCount, rightCount);
                    }
                    return Long.compare(left.getId(), right.getId());
                })
                .orElse(questions.get(0));
    }

    private ExerciseQuestionResponse toQuestionResponse(ExerciseQuestionEntity question) {
        return ExerciseQuestionResponse.builder()
                .id(question.getId())
                .type(QUESTION_TYPE)
                .difficultyLabel(resolveDifficultyLabel(question.getDifficulty()))
                .title(question.getTitle())
                .contentMarkdown(buildQuestionMarkdown(question))
                .categoryCode(question.getCategoryCode())
                .difficultyCode(question.getDifficulty())
                .starterCode(buildStarterCode(question))
                .language(LANGUAGE)
                .hint(question.getHint())
                .build();
    }

    private String buildQuestionMarkdown(ExerciseQuestionEntity question) {
        StringBuilder builder = new StringBuilder();
        builder.append(question.getPrompt());
        if (StringUtils.hasText(question.getHint())) {
            builder.append("\n\n---\n\n");
            builder.append("**提示：** ").append(question.getHint().trim());
        }
        return builder.toString();
    }

    private String buildStarterCode(ExerciseQuestionEntity question) {
        String className = sanitizeClassName(question.getTitle());
        return "public class " + className + " {\n"
                + "    public static void main(String[] args) {\n"
                + "        // TODO: 请在这里完成你的解答\n"
                + "    }\n"
                + "}\n";
    }

    private EvaluationResult evaluateAnswer(Long userId, ExerciseQuestionEntity question, String answer) {
        String inputSummary = "题目 #" + question.getId() + "：" + safeText(question.getTitle());
        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                userId, null, AgentTraceService.WORKFLOW_EXERCISE_GRADING, inputSummary
        );
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(AgentRole.EXAMINER);
        long stepStartMs = System.currentTimeMillis();
        try {
            ResponseEntity<ChatResponse, AiExerciseEvaluationResult> responseEntity = resolved.taskClient().prompt()
                    .system(buildExerciseGradingSystemPrompt())
                    .user(buildExerciseGradingUserPrompt(question, answer))
                    .call()
                    .responseEntity(AiExerciseEvaluationResult.class);
            TokenUsage usage = TokenUsage.from(responseEntity.response());
            EvaluationResult result = normalizeAiResult(responseEntity.entity(), question);
            long latencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            agentTraceService.recordModelStep(
                    runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                    inputSummary, "得分：" + result.score() + "，" + result.summary(),
                    Map.of("exerciseId", question.getId(), "score", result.score(), "correct", result.correct()),
                    usage, latencyMs
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_COMPLETED, result.summary(), null);
            return result;
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            log.warn("AI 批改失败，回退规则评分，exerciseId={}", question.getId(), ex);
            EvaluationResult fallback = evaluateAnswerFallback(question, answer);
            agentTraceService.recordModelStep(
                    runContext, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_FAILED,
                    inputSummary, "已降级规则评分：" + fallback.score(),
                    Map.of("exerciseId", question.getId(), "fallbackRuleUsed", true),
                    TokenUsage.ZERO, latencyMs
            );
            agentTraceService.finishRun(runContext, AgentTraceService.STATUS_COMPLETED,
                    "降级规则评分：" + fallback.summary(), ex.getMessage());
            return fallback;
        }
    }

    private String buildExerciseGradingSystemPrompt() {
        return "你是严谨的 Java 练习题批改助手。请根据题目、参考答案、题目解析和用户提交内容进行评分与点评，且只返回 JSON，不要输出 Markdown、解释、代码块标记或额外文本。"
                + "JSON 字段固定为：correct、score、summary、feedbackMarkdown、referenceAnswerMarkdown、suggestions。"
                + "其中 correct 为布尔值，score 为 0 到 100 的整数，summary 为一句中文结论，feedbackMarkdown 为可直接渲染的 Markdown，referenceAnswerMarkdown 为参考答案与解析的 Markdown，suggestions 为字符串数组。"
                + "批改时应优先判断用户答案是否真正解决题意，再综合代码质量、边界处理、命名与可读性给出反馈。";
    }

    private String buildExerciseGradingUserPrompt(ExerciseQuestionEntity question, String answer) {
        return "请批改下面的 Java 练习题并只返回 JSON：\n"
                + "题目ID：" + question.getId() + "\n"
                + "题目标题：" + safeText(question.getTitle()) + "\n"
                + "题目分类：" + safeText(question.getCategoryCode()) + "\n"
                + "题目难度：" + safeText(question.getDifficulty()) + "\n"
                + "题目内容：\n" + safeText(question.getPrompt()) + "\n\n"
                + "题目提示：\n" + safeText(question.getHint()) + "\n\n"
                + "参考答案：\n" + safeText(question.getReferenceAnswer()) + "\n\n"
                + "题目解析：\n" + safeText(question.getAnalysis()) + "\n\n"
                + "用户提交答案：\n" + answer + "\n\n"
                + "要求：\n"
                + "1. correct 根据答案是否真正完成题意判断。\n"
                + "2. score 必须是 0-100 的整数。\n"
                + "3. feedbackMarkdown 用中文输出，必须包含评分、优点、问题、改进建议等内容。\n"
                + "4. referenceAnswerMarkdown 要给出参考答案代码块与解析；如果题目本身没有参考答案，也要尽量根据题目解析整理为 Markdown。\n"
                + "5. suggestions 数组最多 5 条，内容要具体可执行。\n"
                + "6. 不要输出任何 JSON 之外的内容。";
    }

    private EvaluationResult normalizeAiResult(AiExerciseEvaluationResult rawResult, ExerciseQuestionEntity question) {
        if (rawResult == null) {
            throw new BusinessException("AI 返回内容为空");
        }

        int score = rawResult.score() == null ? 0 : Math.max(0, Math.min(100, rawResult.score()));
        boolean correct = rawResult.correct() != null ? rawResult.correct() : score >= 75;
        String summary = StringUtils.hasText(rawResult.summary())
                ? rawResult.summary().trim()
                : (correct ? "答案整体正确。" : "答案未完全满足题意。");
        List<String> suggestions = normalizeSuggestions(rawResult.suggestions(), question, score, correct);
        String feedbackMarkdown = StringUtils.hasText(rawResult.feedbackMarkdown())
                ? rawResult.feedbackMarkdown().trim()
                : buildFallbackAiFeedbackMarkdown(score, summary, suggestions, question);
        String referenceAnswerMarkdown = StringUtils.hasText(rawResult.referenceAnswerMarkdown())
                ? rawResult.referenceAnswerMarkdown().trim()
                : buildReferenceAnswerMarkdown(question);
        return new EvaluationResult(correct, score, summary, feedbackMarkdown, referenceAnswerMarkdown, suggestions);
    }

    private List<String> normalizeSuggestions(List<String> suggestions, ExerciseQuestionEntity question, int score, boolean correct) {
        List<String> normalized = new ArrayList<>();
        if (suggestions != null) {
            for (String suggestion : suggestions) {
                if (StringUtils.hasText(suggestion)) {
                    normalized.add(suggestion.trim());
                }
            }
        }
        if (normalized.isEmpty()) {
            normalized.add(correct ? "可以继续优化代码结构与边界处理。" : "建议结合参考答案补全关键实现步骤。");
        }
        if (normalized.size() > 5) {
            return normalized.subList(0, 5);
        }
        return normalized;
    }

    private String buildFallbackAiFeedbackMarkdown(int score, String summary, List<String> suggestions, ExerciseQuestionEntity question) {
        StringBuilder builder = new StringBuilder();
        builder.append("### AI 批改结果\n");
        builder.append("- 综合得分：**").append(score).append("/100**\n");
        builder.append("- 结论：").append(summary).append("\n\n");
        builder.append("### 改进建议\n");
        for (String suggestion : suggestions) {
            builder.append("- ").append(suggestion).append("\n");
        }
        if (StringUtils.hasText(question.getAnalysis())) {
            builder.append("\n### 题目解析\n").append(question.getAnalysis().trim());
        }
        return builder.toString();
    }

    private String safeText(String value) {
        return StringUtils.hasText(value) ? value.trim() : "无";
    }

    private EvaluationResult evaluateAnswerFallback(ExerciseQuestionEntity question, String answer) {
        String normalizedAnswer = answer.toLowerCase(Locale.ROOT);
        String normalizedReference = normalizeOptionalText(question.getReferenceAnswer());
        String normalizedAnalysis = normalizeOptionalText(question.getAnalysis());

        int score = 20;
        List<String> strengths = new ArrayList<>();
        List<String> improvements = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        if (normalizedAnswer.contains("class ")) {
            score += 20;
            strengths.add("包含了类定义，代码结构较完整");
        } else {
            improvements.add("建议补充完整的类定义，便于直接运行");
        }

        if (normalizedAnswer.contains("public static void main")) {
            score += 20;
            strengths.add("具备可执行入口方法");
        } else {
            improvements.add("建议提供 `main` 方法，方便在线运行验证");
        }

        if (normalizedAnswer.contains("system.out.print")) {
            score += 10;
            strengths.add("使用了标准输出，便于展示结果");
        } else {
            improvements.add("建议输出关键结果，方便校验执行结果");
        }

        int overlapScore = calculateKeywordOverlapScore(answer, normalizedReference);
        score += overlapScore;
        if (overlapScore >= 20) {
            strengths.add("核心实现与参考答案关键词匹配度较高");
        } else if (StringUtils.hasText(normalizedReference)) {
            improvements.add("与参考解法相比，仍可补充关键实现细节");
        }

        if (normalizedAnswer.contains("for (") || normalizedAnswer.contains("while (") || normalizedAnswer.contains("stream()")) {
            score += 10;
            strengths.add("体现了较清晰的处理流程");
        }

        if (normalizedAnswer.contains("if (") || normalizedAnswer.contains("switch (")) {
            score += 5;
            strengths.add("考虑到了条件判断逻辑");
        }

        score = Math.min(score, question.getScore() == null ? 100 : question.getScore());
        boolean correct = score >= 75;
        String summary = correct ? "答案整体正确，已经具备较好的可运行性与思路完整度。" : "答案已具备部分思路，但还需要补足关键实现与运行细节。";

        if (improvements.isEmpty()) {
            improvements.add("可以进一步优化命名、注释与边界处理，使代码更健壮");
        }
        suggestions.addAll(improvements);
        if (!StringUtils.hasText(normalizedAnalysis)) {
            normalizedAnalysis = "可结合题意进一步检查边界条件、输出格式与代码可读性。";
        }

        String feedbackMarkdown = buildFeedbackMarkdown(score, strengths, improvements, normalizedAnalysis);
        return new EvaluationResult(correct, score, summary, feedbackMarkdown, buildReferenceAnswerMarkdown(question), suggestions);
    }

    private int calculateKeywordOverlapScore(String answer, String referenceAnswer) {
        if (!StringUtils.hasText(referenceAnswer)) {
            return 10;
        }
        Map<String, Integer> refKeywords = extractKeywordFrequency(referenceAnswer);
        if (refKeywords.isEmpty()) {
            return 10;
        }
        Map<String, Integer> answerKeywords = extractKeywordFrequency(answer);
        int matched = 0;
        int total = 0;
        for (Map.Entry<String, Integer> entry : refKeywords.entrySet()) {
            total += Math.min(entry.getValue(), 2);
            matched += Math.min(answerKeywords.getOrDefault(entry.getKey(), 0), Math.min(entry.getValue(), 2));
        }
        if (total == 0) {
            return 10;
        }
        return Math.min(35, (int) Math.round(matched * 35.0 / total));
    }

    private Map<String, Integer> extractKeywordFrequency(String text) {
        Map<String, Integer> frequency = new LinkedHashMap<>();
        Matcher matcher = JAVA_IDENTIFIER_PATTERN.matcher(text);
        while (matcher.find()) {
            String token = matcher.group().toLowerCase(Locale.ROOT);
            if (token.length() < 3 || JAVA_STOP_WORDS.contains(token)) {
                continue;
            }
            frequency.merge(token, 1, Integer::sum);
        }
        return frequency;
    }

    private String buildFeedbackMarkdown(int score, List<String> strengths, List<String> improvements, String analysis) {
        StringBuilder builder = new StringBuilder();
        builder.append("### 评分说明\n");
        builder.append("- 综合得分：**").append(score).append("/100**\n");
        builder.append("- 评分维度：代码结构、可运行性、实现完整度、思路匹配度\n\n");
        builder.append("### 优点\n");
        for (String item : strengths.isEmpty() ? List.of("已体现出一定的解题思路") : strengths) {
            builder.append("- ").append(item).append("\n");
        }
        builder.append("\n### 可改进点\n");
        for (String item : improvements) {
            builder.append("- ").append(item).append("\n");
        }
        builder.append("\n### 进一步建议\n");
        builder.append(analysis.trim());
        return builder.toString();
    }

    private String buildReferenceAnswerMarkdown(ExerciseQuestionEntity question) {
        StringBuilder builder = new StringBuilder();
        if (StringUtils.hasText(question.getReferenceAnswer())) {
            builder.append("```java\n").append(question.getReferenceAnswer().trim()).append("\n```");
        }
        if (StringUtils.hasText(question.getAnalysis())) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("### 解析\n").append(question.getAnalysis().trim());
        }
        return builder.length() == 0 ? null : builder.toString();
    }

    private String writeSuggestions(List<String> suggestions) {
        try {
            return objectMapper.writeValueAsString(suggestions);
        } catch (JsonProcessingException ex) {
            throw new BusinessException("保存批改建议失败");
        }
    }

    private String resolveCategoryLabel(String categoryCode) {
        return switch (categoryCode) {
            case "syntax" -> "Java 语法";
            case "oop" -> "面向对象";
            case "collection" -> "集合框架";
            case "exception" -> "异常处理";
            case "io" -> "IO 与文件";
            case "thread" -> "并发编程";
            default -> categoryCode;
        };
    }

    private String resolveDifficultyLabel(String difficultyCode) {
        return switch (difficultyCode) {
            case "easy" -> "简单";
            case "medium" -> "中等";
            case "hard" -> "困难";
            default -> difficultyCode;
        };
    }

    private String sanitizeClassName(String text) {
        String normalized = text == null ? "ExerciseAnswer" : text.replaceAll("[^A-Za-z0-9]+", " ").trim();
        if (!StringUtils.hasText(normalized)) {
            return "ExerciseAnswer";
        }
        String[] parts = normalized.split("\\s+");
        StringBuilder builder = new StringBuilder();
        for (String part : parts) {
            if (part.isBlank()) {
                continue;
            }
            builder.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) {
                builder.append(part.substring(1));
            }
        }
        String className = builder.length() == 0 ? "ExerciseAnswer" : builder.toString();
        if (!Character.isJavaIdentifierStart(className.charAt(0))) {
            className = "Exercise" + className;
        }
        return className;
    }

    private String normalizeRequiredText(String text, String message) {
        String normalized = normalizeOptionalText(text);
        if (!StringUtils.hasText(normalized)) {
            throw new BusinessException(message);
        }
        return normalized;
    }

    private String normalizeOptionalText(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        return text.trim();
    }

    private record EvaluationResult(boolean correct,
                                    int score,
                                    String summary,
                                    String feedbackMarkdown,
                                    String referenceAnswerMarkdown,
                                    List<String> suggestions) {
    }

    private record AiExerciseEvaluationResult(Boolean correct,
                                              Integer score,
                                              String summary,
                                              String feedbackMarkdown,
                                              String referenceAnswerMarkdown,
                                              List<String> suggestions) {
    }

    private static final Set<String> JAVA_STOP_WORDS = Set.of(
            "public", "class", "static", "void", "main", "string", "args", "return", "new", "int", "long", "double",
            "float", "boolean", "char", "byte", "short", "null", "true", "false", "this", "else", "for", "while", "switch",
            "case", "break", "continue", "import", "package", "system", "out", "print", "println"
    );
}
