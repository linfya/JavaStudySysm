package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.javastudysysm.agent.config.AppProperties;
import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.entity.ChatMessageEntity;
import com.javastudysysm.agent.entity.ConversationEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.ChatMessageMapper;
import com.javastudysysm.agent.mapper.ConversationMapper;
import com.javastudysysm.agent.mapper.NewChatMapper;
import com.javastudysysm.agent.security.UserSession;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.NewChatService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class NewChatServiceImpl extends ServiceImpl<NewChatMapper, ChatMessageEntity> implements NewChatService {

    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String STATUS_STREAMING = "STREAMING";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_FAILED = "FAILED";
    private static final int TITLE_MAX_LENGTH = 40;
    private static final int PREVIEW_MAX_LENGTH = 120;
    private static final String DEFAULT_ERROR_MESSAGE = "抱歉，消息生成失败，请稍后重试。";
    private static final String DEFAULT_EMPTY_MESSAGE = "抱歉，我暂时没有生成到有效内容，请稍后重试。";

    @Qualifier("springAiQwenClient")
    private final ChatClient springAiQwenClient;
    private final AuthService authService;
    private final ConversationMapper conversationMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final AppProperties appProperties;

    @Override
    public Flux<String> newChat(ChatStreamRequest request) {
        UserSession userSession = authService.getCurrentSession();
        String question = normalizeRequiredText(request.getMessage(), "消息内容不能为空");
        String skillCode = resolveSkillCode(request.getSkillCode());
        String studyPlanContext = normalizeOptionalText(request.getStudyPlanContext());
        String errorBookContext = normalizeOptionalText(request.getErrorBookContext());
        ConversationEntity conversation = prepareConversation(userSession.getUserId(), request, skillCode, question);
        int nextSeqNo = chatMessageMapper.findTopByConversationIdOrderBySeqNoDesc(conversation.getId())
                .map(ChatMessageEntity::getSeqNo)
                .orElse(0) + 1;

        createMessage(conversation.getId(), ROLE_USER, question, nextSeqNo, STATUS_COMPLETED, skillCode);
        ChatMessageEntity assistantMessage = createMessage(conversation.getId(), ROLE_ASSISTANT, "", nextSeqNo + 1, STATUS_STREAMING, skillCode);
        String prompt = buildPrompt(skillCode, question, studyPlanContext, errorBookContext);
        String skillToolName = resolveSkillToolName(skillCode);
        String conversationMemoryId = buildConversationMemoryId(userSession.getUserId(), conversation.getId());
        StringBuilder assistantContent = new StringBuilder();

        return springAiQwenClient.prompt()
                .advisors(advisors -> advisors.param("chat_memory_conversation_id" , conversationMemoryId))
                .toolNames(skillToolName)
                .user(prompt)
                .stream()
                .content()
                .switchIfEmpty(Flux.just(DEFAULT_EMPTY_MESSAGE))
                .map(chunk -> chunk == null ? "" : chunk)
                .doOnNext(assistantContent::append)
                .doOnComplete(() -> finishAssistantMessage(conversation, assistantMessage, skillCode, assistantContent.toString(), STATUS_COMPLETED))
                .doOnError(ex -> finishAssistantMessage(conversation, assistantMessage, skillCode, assistantContent.toString(), STATUS_FAILED))
                .onErrorResume(ex -> assistantContent.length() == 0 ? Flux.just(DEFAULT_ERROR_MESSAGE) : Flux.empty());
    }

    private ConversationEntity prepareConversation(Long userId, ChatStreamRequest request, String skillCode, String question) {
        if (request.getConversationId() != null) {
            ConversationEntity existing = conversationMapper.findByIdAndUserIdAndDeletedFalse(request.getConversationId(), userId)
                    .orElseThrow(() -> new BusinessException("会话不存在或无权访问"));
            if (StringUtils.hasText(request.getClientId()) && !StringUtils.hasText(existing.getClientId())) {
                existing.setClientId(request.getClientId().trim());
                updateConversation(existing);
            }
            return existing;
        }

        ConversationEntity conversation = new ConversationEntity();
        conversation.setUserId(userId);
        conversation.setClientId(normalizeOptionalText(request.getClientId()));
        conversation.setTitle(abbreviate(question, TITLE_MAX_LENGTH));
        conversation.setSkillCode(skillCode);
        conversation.setLastMessagePreview(abbreviate(question, PREVIEW_MAX_LENGTH));
        conversation.setMessageCount(0);
        conversation.setDeleted(false);
        conversation.setLastActiveAt(LocalDateTime.now());
        if (conversationMapper.insert(conversation) != 1 || conversation.getId() == null) {
            throw new BusinessException("创建会话失败");
        }
        return conversation;
    }

    private ChatMessageEntity createMessage(Long conversationId, String role, String content, int seqNo, String status, String skillCode) {
        ChatMessageEntity message = new ChatMessageEntity();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content == null ? "" : content);
        message.setSeqNo(seqNo);
        message.setStatus(status);
        message.setSkillCode(skillCode);
        if (baseMapper.insert(message) != 1 || message.getId() == null) {
            throw new BusinessException("保存聊天消息失败");
        }
        return message;
    }

    private void finishAssistantMessage(ConversationEntity conversation,
                                        ChatMessageEntity assistantMessage,
                                        String skillCode,
                                        String assistantContent,
                                        String status) {
        String finalContent = StringUtils.hasText(assistantContent) ? assistantContent : DEFAULT_ERROR_MESSAGE;
        assistantMessage.setContent(finalContent);
        assistantMessage.setStatus(status);
        assistantMessage.setSkillCode(skillCode);
        if (baseMapper.updateById(assistantMessage) != 1) {
            throw new BusinessException("更新 AI 消息失败");
        }

        conversation.setSkillCode(skillCode);
        conversation.setLastMessagePreview(abbreviate(finalContent, PREVIEW_MAX_LENGTH));
        conversation.setLastActiveAt(LocalDateTime.now());
        conversation.setMessageCount((conversation.getMessageCount() == null ? 0 : conversation.getMessageCount()) + 2);
        updateConversation(conversation);
    }

    private void updateConversation(ConversationEntity conversation) {
        if (conversationMapper.updateById(conversation) != 1) {
            throw new BusinessException("更新会话失败");
        }
    }

    private String resolveSkillCode(String skillCode) {
        String normalizedSkillCode = normalizeOptionalText(skillCode);
        return StringUtils.hasText(normalizedSkillCode)
                ? normalizedSkillCode
                : appProperties.getChat().getDefaultSkill();
    }

    private String buildPrompt(String skillCode, String question, String studyPlanContext, String errorBookContext) {
        String skillToolName = resolveSkillToolName(skillCode);
        String prompt = switch (skillCode) {
            case "code-generate" -> "请先调用工具 " + skillToolName + " 获取你的角色与输出规则，再基于工具返回内容完成回答。\n\n用户需求：\n" + question;
            case "code-fix" -> "请先调用工具 " + skillToolName + " 获取你的角色与输出规则，再基于工具返回内容完成回答。\n\n用户问题：\n" + question;
            case "code-optimize" -> "请先调用工具 " + skillToolName + " 获取你的角色与输出规则，再基于工具返回内容完成回答。\n\n待优化内容：\n" + question;
            case "java-tutor" -> "请先调用工具 " + skillToolName + " 获取你的角色与输出规则，再基于工具返回内容完成回答。\n\n问题：\n" + question;
            default -> question;
        };

        boolean hasStudyPlanContext = StringUtils.hasText(studyPlanContext);
        boolean hasErrorBookContext = StringUtils.hasText(errorBookContext);
        if (!hasStudyPlanContext && !hasErrorBookContext) {
            return prompt;
        }

        StringBuilder contextPrompt = new StringBuilder();
        if (hasStudyPlanContext) {
            contextPrompt.append(studyPlanContext.trim()).append("\n\n");
        }
        if (hasErrorBookContext) {
            contextPrompt.append(errorBookContext.trim()).append("\n\n");
        }

        return contextPrompt
                .append("请先调用工具 ")
                .append(skillToolName)
                .append(" 获取你的角色与输出规则，再结合上述")
                .append(hasStudyPlanContext && hasErrorBookContext ? "学习计划和错题本" : hasStudyPlanContext ? "学习计划" : "错题本")
                .append("上下文回答。\n\n用户当前输入：\n")
                .append(question)
                .toString();
    }

    private String resolveSkillToolName(String skillCode) {
        return switch (skillCode) {
            case "code-generate" -> "codeGenerateSkill";
            case "code-fix" -> "codeFixSkill";
            case "code-optimize" -> "codeOptimizeSkill";
            case "java-tutor" -> "javaTutorSkill";
            default -> "javaTutorSkill";
        };
    }

    private String normalizeRequiredText(String text, String errorMessage) {
        String normalized = normalizeOptionalText(text);
        if (!StringUtils.hasText(normalized)) {
            throw new BusinessException(errorMessage);
        }
        return normalized;
    }

    private String normalizeOptionalText(String text) {
        if (text == null) {
            return null;
        }
        String normalized = text.trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String buildConversationMemoryId(Long userId, Long conversationId) {
        return "chat_memory_conversation_id:" + userId + ":" + conversationId;
    }

    private String abbreviate(String text, int maxLength) {
        if (!StringUtils.hasText(text)) {
            return "新对话";
        }
        String normalized = text.replace("\r", " ").replace("\n", " ").trim();
        if (normalized.length() <= maxLength) {
            return normalized;
        }
        return normalized.substring(0, maxLength) + "...";
    }
}
