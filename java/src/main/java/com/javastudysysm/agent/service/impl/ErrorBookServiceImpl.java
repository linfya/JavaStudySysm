package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.javastudysysm.agent.dto.study.ErrorBookItemCreateRequest;
import com.javastudysysm.agent.dto.study.ErrorBookItemDetailResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemResponse;
import com.javastudysysm.agent.dto.study.ErrorBookItemUpdateRequest;
import com.javastudysysm.agent.entity.ErrorBookItemEntity;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import com.javastudysysm.agent.entity.ExerciseSubmissionEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseQuestionMapper;
import com.javastudysysm.agent.mapper.ExerciseSubmissionMapper;
import com.javastudysysm.agent.service.ErrorBookService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ErrorBookServiceImpl implements ErrorBookService {

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String QUESTION_TYPE = "Java 编程题";

    private final ErrorBookItemMapper errorBookItemMapper;
    private final ExerciseQuestionMapper exerciseQuestionMapper;
    private final ExerciseSubmissionMapper exerciseSubmissionMapper;

    @Override
    @Transactional
    public ErrorBookItemResponse createItem(Long userId, ErrorBookItemCreateRequest request) {
        ExerciseQuestionEntity question = exerciseQuestionMapper.selectEnabledById(request.getExerciseId());
        if (question == null) {
            throw new BusinessException("练习题不存在");
        }
        ExerciseSubmissionEntity submission = exerciseSubmissionMapper.selectByExerciseIdAndUserId(request.getSubmissionId(), request.getExerciseId(), userId);
        if (submission == null) {
            throw new BusinessException("提交记录不存在");
        }
        ErrorBookItemEntity existing = errorBookItemMapper.selectBySubmissionIdAndUserId(request.getSubmissionId(), userId);
        if (existing != null) {
            return toSummary(existing, question);
        }

        ErrorBookItemEntity entity = new ErrorBookItemEntity();
        entity.setUserId(userId);
        entity.setExerciseId(request.getExerciseId());
        entity.setSubmissionId(request.getSubmissionId());
        entity.setMastered(false);
        entity.setReviewCount(0);
        entity.setLastReviewedAt(null);
        entity.setMasteredAt(null);
        entity.setNote(null);
        entity.setDeleted(false);
        if (errorBookItemMapper.insert(entity) != 1 || entity.getId() == null) {
            throw new BusinessException("加入错题本失败");
        }
        return toSummary(entity, question);
    }

    @Override
    public List<ErrorBookItemResponse> listItems(Long userId) {
        return errorBookItemMapper.findByUserId(userId).stream()
                .map(item -> toSummary(item, requireQuestion(item.getExerciseId())))
                .toList();
    }

    @Override
    public ErrorBookItemDetailResponse getItemDetail(Long userId, Long itemId) {
        ErrorBookItemEntity item = requireItem(userId, itemId);
        return toDetail(item, requireQuestion(item.getExerciseId()), requireSubmission(userId, item.getSubmissionId()));
    }

    @Override
    @Transactional
    public ErrorBookItemDetailResponse updateItem(Long userId, Long itemId, ErrorBookItemUpdateRequest request) {
        ErrorBookItemEntity item = requireItem(userId, itemId);
        boolean mastered = Boolean.TRUE.equals(request.getMastered());
        LocalDateTime now = LocalDateTime.now();

        LambdaUpdateWrapper<ErrorBookItemEntity> updateWrapper = new LambdaUpdateWrapper<ErrorBookItemEntity>()
                .eq(ErrorBookItemEntity::getId, itemId)
                .eq(ErrorBookItemEntity::getUserId, userId)
                .set(ErrorBookItemEntity::getMastered, mastered)
                .set(ErrorBookItemEntity::getLastReviewedAt, now)
                .set(ErrorBookItemEntity::getReviewCount, (item.getReviewCount() == null ? 0 : item.getReviewCount()) + 1);
        if (mastered) {
            updateWrapper.set(ErrorBookItemEntity::getMasteredAt, now);
        } else {
            updateWrapper.setSql("mastered_at = NULL");
        }
        if (errorBookItemMapper.update(null, updateWrapper) != 1) {
            throw new BusinessException("更新错题状态失败");
        }
        return getItemDetail(userId, itemId);
    }

    @Override
    @Transactional
    public void deleteItem(Long userId, Long itemId) {
        ErrorBookItemEntity item = requireItem(userId, itemId);
        if (errorBookItemMapper.deleteById(item.getId()) != 1) {
            throw new BusinessException("删除错题失败");
        }
    }

    private ErrorBookItemEntity requireItem(Long userId, Long itemId) {
        ErrorBookItemEntity item = errorBookItemMapper.selectByIdAndUserId(itemId, userId);
        if (item == null) {
            throw new BusinessException("错题记录不存在");
        }
        return item;
    }

    private ExerciseQuestionEntity requireQuestion(Long exerciseId) {
        ExerciseQuestionEntity question = exerciseQuestionMapper.selectEnabledById(exerciseId);
        if (question == null) {
            throw new BusinessException("练习题不存在");
        }
        return question;
    }

    private ExerciseSubmissionEntity requireSubmission(Long userId, Long submissionId) {
        ExerciseSubmissionEntity submission = exerciseSubmissionMapper.selectByIdAndUserId(submissionId, userId);
        if (submission == null) {
            throw new BusinessException("提交记录不存在");
        }
        return submission;
    }

    private ErrorBookItemResponse toSummary(ErrorBookItemEntity item, ExerciseQuestionEntity question) {
        return ErrorBookItemResponse.builder()
                .id(item.getId())
                .title(question.getTitle())
                .date(formatDate(item.getCreatedAt()))
                .mastered(Boolean.TRUE.equals(item.getMastered()))
                .questionType(QUESTION_TYPE)
                .build();
    }

    private ErrorBookItemDetailResponse toDetail(ErrorBookItemEntity item,
                                                 ExerciseQuestionEntity question,
                                                 ExerciseSubmissionEntity submission) {
        String analysisMarkdown = buildAnalysisMarkdown(question, submission);
        return ErrorBookItemDetailResponse.builder()
                .id(item.getId())
                .title(question.getTitle())
                .questionType(QUESTION_TYPE)
                .mastered(Boolean.TRUE.equals(item.getMastered()))
                .createdAt(formatDateTime(item.getCreatedAt()))
                .questionContent(question.getPrompt())
                .wrongAnswer(submission.getAnswerText())
                .analysisMarkdown(analysisMarkdown)
                .build();
    }

    private String buildAnalysisMarkdown(ExerciseQuestionEntity question, ExerciseSubmissionEntity submission) {
        StringBuilder builder = new StringBuilder();
        if (submission.getExplanationText() != null && !submission.getExplanationText().isBlank()) {
            builder.append(submission.getExplanationText().trim());
        }
        if (question.getAnalysis() != null && !question.getAnalysis().isBlank()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("### 题目解析\n").append(question.getAnalysis().trim());
        }
        if (question.getReferenceAnswer() != null && !question.getReferenceAnswer().isBlank()) {
            if (builder.length() > 0) {
                builder.append("\n\n");
            }
            builder.append("### 参考答案\n```java\n").append(question.getReferenceAnswer().trim()).append("\n```");
        }
        return builder.toString();
    }

    private String formatDate(LocalDateTime time) {
        return time == null ? "" : DATE_FORMATTER.format(time);
    }

    private String formatDateTime(LocalDateTime time) {
        return time == null ? "" : DATE_TIME_FORMATTER.format(time);
    }
}
