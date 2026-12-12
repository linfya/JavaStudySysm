package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.javastudysysm.agent.ai.agents.RouterAgent;
import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.orchestration.ChatOrchestrator;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewChatServiceImpl extends ServiceImpl<NewChatMapper, ChatMessageEntity> implements NewChatService {

    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String STATUS_STREAMING = "STREAMING";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final int TITLE_MAX_LENGTH = 40;
    private static final int PREVIEW_MAX_LENGTH = 120;
    private static final String DEFAULT_ERROR_MESSAGE = "抱歉，消息生成失败，请稍后重试。";

    private final ChatOrchestrator chatOrchestrator;
    private final AuthService authService;
    private final ConversationMapper conversationMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final SkillLoader skillLoader;

    @Override
    public Flux<String> newChat(ChatStreamRequest request) {
        AtomicBoolean emittedToken = new AtomicBoolean(false);
        return streamChatEvents(request)
                .flatMap(event -> {
                    if (AgentEvent.TYPE_TOKEN.equals(event.type()) && event.content() != null) {
                        emittedToken.set(true);
                        return Flux.just(event.content());
                    }
                    if (AgentEvent.TYPE_ERROR.equals(event.type()) && !emittedToken.get()) {
                        return Flux.just(StringUtils.hasText(event.content()) ? event.content() : DEFAULT_ERROR_MESSAGE);
                    }
                    return Flux.empty();
                });
    }

    @Override
    public Flux<AgentEvent> streamChatEvents(ChatStreamRequest request) {
        UserSession userSession = authService.getCurrentSession();
        String question = normalizeRequiredText(request.getMessage(), "消息内容不能为空");
        String requestedSkillCode = resolveRequestedSkillCode(request.getSkillCode());
        String studyPlanContext = normalizeOptionalText(request.getStudyPlanContext());
        String errorBookContext = normalizeOptionalText(request.getErrorBookContext());

        ConversationEntity conversation = prepareConversation(userSession.getUserId(), request, requestedSkillCode, question);
        int nextSeqNo = chatMessageMapper.findTopByConversationIdOrderBySeqNoDesc(conversation.getId())
                .map(ChatMessageEntity::getSeqNo)
                .orElse(0) + 1;

        createMessage(conversation.getId(), ROLE_USER, question, nextSeqNo, STATUS_COMPLETED, requestedSkillCode);
        ChatMessageEntity assistantMessage = createMessage(
                conversation.getId(), ROLE_ASSISTANT, "", nextSeqNo + 1, STATUS_STREAMING, requestedSkillCode
        );

        ChatOrchestrator.OrchestrationRequest orchestrationRequest = new ChatOrchestrator.OrchestrationRequest(
                userSession.getUserId(),
                conversation.getId(),
                assistantMessage.getId(),
                buildConversationMemoryId(userSession.getUserId(), conversation.getId()),
                requestedSkillCode,
                question,
                studyPlanContext,
                errorBookContext
        );

        return chatOrchestrator.orchestrate(
                orchestrationRequest,
                (effectiveSkillCode, content, status, fallbackContent, totalUsage) ->
                        finishAssistantMessage(conversation, assistantMessage, effectiveSkillCode, content, status, fallbackContent, totalUsage)
        );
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
                                        String status,
                                        String fallbackContent,
                                        TokenUsage usage) {
        String finalContent = StringUtils.hasText(assistantContent) ? assistantContent : fallbackContent;
        assistantMessage.setContent(finalContent);
        assistantMessage.setStatus(status);
        assistantMessage.setSkillCode(StringUtils.hasText(skillCode) ? skillCode : RouterAgent.AUTO_SKILL_CODE);
        if (usage != null && usage.isPositive()) {
            assistantMessage.setPromptTokens(usage.promptTokens());
            assistantMessage.setCompletionTokens(usage.completionTokens());
            assistantMessage.setTotalTokens(usage.totalTokens());
        }
        if (baseMapper.updateById(assistantMessage) != 1) {
            throw new BusinessException("更新 AI 消息失败");
        }

        conversation.setSkillCode(assistantMessage.getSkillCode());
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

    private String resolveRequestedSkillCode(String skillCode) {
        String normalized = normalizeOptionalText(skillCode);
        if (!StringUtils.hasText(normalized) || RouterAgent.AUTO_SKILL_CODE.equalsIgnoreCase(normalized)) {
            return RouterAgent.AUTO_SKILL_CODE;
        }
        return skillLoader.exists(normalized) ? normalized : RouterAgent.AUTO_SKILL_CODE;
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
