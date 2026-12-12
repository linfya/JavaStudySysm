package com.javastudysysm.agent.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.graph.GradingGraph;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Slf4j
@Service
@RequiredArgsConstructor
public class ExerciseServiceImpl implements ExerciseService {

    private static final String QUESTION_TYPE = "Java 编程题";
    private static final String LANGUAGE = "java";
    private static final List<SelectOptionResponse> DEFAULT_DIFFICULTIES = List.of(
            new SelectOptionResponse("简单", "easy"),
            new SelectOptionResponse("中等", "medium"),
            new SelectOptionResponse("困难", "hard")
    );

    private final ExerciseQuestionMapper exerciseQuestionMapper;
    private final ExerciseSubmissionMapper exerciseSubmissionMapper;
    private final ErrorBookItemMapper errorBookItemMapper;
    private final GradingGraph gradingGraph;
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
        List<ExerciseQuestionEntity> questions = exerciseQuestionMapper.findEnabledByFilters(
                normalizeOptionalText(categoryCode), normalizeOptionalText(difficultyCode));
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

        // 通过 StateGraph 在事务外完成：Docker 沙箱编译运行 → Examiner 结合实测结果评分 → 错因归因
        GradingGraph.GradingGraphOutput graphOutput = gradingGraph.execute(userId, question, answer);
        GradingGraph.GradingEvaluation eval = graphOutput.evaluation();

        PersistedSubmission persisted = transactionTemplate.execute(status -> {
            ExerciseSubmissionEntity entity = new ExerciseSubmissionEntity();
            entity.setUserId(userId);
            entity.setExerciseId(exerciseId);
            entity.setAnswerText(answer);
            entity.setScore(eval.score());
            entity.setIsCorrect(eval.correct());
            entity.setCommentText(eval.summary());
            entity.setExplanationText(eval.feedbackMarkdown());
            entity.setSuggestionsJson(writeSuggestions(eval.suggestions()));
            entity.setSubmittedAt(LocalDateTime.now());
            if (exerciseSubmissionMapper.insert(entity) != 1 || entity.getId() == null) {
                throw new BusinessException("提交练习失败");
            }

            // 未通过时由 GradingGraph 自动归入错题本，形成闭环
            Long errorBookItemId = null;
            if (graphOutput.shouldAddErrorBook()) {
                ErrorBookItemEntity existing = errorBookItemMapper.selectBySubmissionIdAndUserId(entity.getId(), userId);
                if (existing != null) {
                    errorBookItemId = existing.getId();
                } else {
                    ErrorBookItemEntity item = new ErrorBookItemEntity();
                    item.setUserId(userId);
                    item.setExerciseId(exerciseId);
                    item.setSubmissionId(entity.getId());
                    item.setMastered(false);
                    item.setReviewCount(0);
                    item.setNote(StringUtils.hasText(graphOutput.diagnosisNote())
                            ? graphOutput.diagnosisNote()
                            : eval.summary());
                    item.setDeleted(false);
                    if (errorBookItemMapper.insert(item) == 1) {
                        errorBookItemId = item.getId();
                    }
                }
            }
            return new PersistedSubmission(entity.getId(), errorBookItemId);
        });
        if (persisted == null) {
            throw new BusinessException("提交练习失败");
        }

        // 同步更新学习者对应知识点的掌握度与遗忘曲线复习时间
        learnerMasteryService.recordExerciseOutcome(
                userId, question.getCategoryCode(), question.getTitle(),
                eval.score(), eval.correct()
        );

        return ExerciseEvaluationResponse.builder()
                .submissionId(persisted.submissionId())
                .runId(graphOutput.runId())
                .correct(eval.correct())
                .score(eval.score())
                .summary(eval.summary())
                .feedbackMarkdown(eval.feedbackMarkdown())
                .referenceAnswerMarkdown(eval.referenceAnswerMarkdown())
                .addedToErrorBook(persisted.errorBookItemId() != null)
                .errorBookItemId(persisted.errorBookItemId())
                .sandboxResult(graphOutput.sandboxResult())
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

    private String writeSuggestions(List<String> suggestions) {
        try {
            return objectMapper.writeValueAsString(suggestions == null ? List.of() : suggestions);
        } catch (JsonProcessingException ex) {
            throw new BusinessException("保存批改建议失败");
        }
    }

    private String resolveCategoryLabel(String categoryCode) {
        return switch (categoryCode) {
            case "syntax" -> "Java 语法";
            case "oop" -> "面向对象";
            case "collection", "collections" -> "集合框架";
            case "exception" -> "异常处理";
            case "io" -> "IO 与文件";
            case "thread", "concurrency" -> "并发编程";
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

    private record PersistedSubmission(Long submissionId, Long errorBookItemId) {
    }
}
