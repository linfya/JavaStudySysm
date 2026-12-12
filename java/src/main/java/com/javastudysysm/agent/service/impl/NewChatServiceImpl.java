package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
@RequiredArgsConstructor
public class NewChatServiceImpl extends ServiceImpl<NewChatMapper, ChatMessageEntity> implements NewChatService {

    private static final String ROLE_USER = "user";
    private static final String ROLE_ASSISTANT = "assistant";
    private static final String STATUS_STREAMING = "STREAMING";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_FAILED = "FAILED";
    private static final String STATUS_CANCELLED = "CANCELLED";
    private static final int TITLE_MAX_LENGTH = 40;
    private static final int PREVIEW_MAX_LENGTH = 120;
    private static final String DEFAULT_ERROR_MESSAGE = "抱歉，消息生成失败，请稍后重试。";
    private static final String DEFAULT_EMPTY_MESSAGE = "抱歉，我暂时没有生成到有效内容，请稍后重试。";
    private static final String DEFAULT_CANCELLED_MESSAGE = "（已停止生成）";

    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final AuthService authService;
    private final ConversationMapper conversationMapper;
    private final ChatMessageMapper chatMessageMapper;
    private final AppProperties appProperties;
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
        String skillCode = resolveSkillCode(request.getSkillCode());
        String studyPlanContext = normalizeOptionalText(request.getStudyPlanContext());
        String errorBookContext = normalizeOptionalText(request.getErrorBookContext());

        ConversationEntity conversation = prepareConversation(userSession.getUserId(), request, skillCode, question);
        int nextSeqNo = chatMessageMapper.findTopByConversationIdOrderBySeqNoDesc(conversation.getId())
                .map(ChatMessageEntity::getSeqNo)
                .orElse(0) + 1;

        createMessage(conversation.getId(), ROLE_USER, question, nextSeqNo, STATUS_COMPLETED, skillCode);
        ChatMessageEntity assistantMessage = createMessage(conversation.getId(), ROLE_ASSISTANT, "", nextSeqNo + 1, STATUS_STREAMING, skillCode);

        AgentRole role = AgentRole.fromSkillCode(skillCode);
        ModelRouter.ResolvedModel resolved = modelRouter.resolve(role);
        String systemPrompt = skillLoader.getPrompt(skillCode);
        String userPrompt = buildUserPrompt(question, studyPlanContext, errorBookContext);
        String conversationMemoryId = buildConversationMemoryId(userSession.getUserId(), conversation.getId());

        AgentTraceService.RunContext runContext = agentTraceService.startRun(
                userSession.getUserId(),
                conversation.getId(),
                AgentTraceService.WORKFLOW_CHAT,
                question
        );
        long stepStartMs = System.currentTimeMillis();
        StringBuilder assistantContent = new StringBuilder();
        AtomicReference<TokenUsage> lastUsage = new AtomicReference<>(TokenUsage.ZERO);
        AtomicBoolean finished = new AtomicBoolean(false);

        Map<String, Object> runMeta = new LinkedHashMap<>();
        runMeta.put("skillCode", skillCode);
        runMeta.put("assistantMessageId", assistantMessage.getId());

        AgentEvent runStartEvent = AgentEvent.runStart(
                runContext.getRunId(), conversation.getId(), AgentTraceService.WORKFLOW_CHAT, runMeta
        );
        AgentEvent agentStartEvent = AgentEvent.agentStart(
                runContext.getRunId(), conversation.getId(), resolved,
                "使用技能 " + skillCode + " 处理问题"
        );

        Flux<AgentEvent> tokenFlux = resolved.chatClient().prompt()
                .advisors(advisors -> advisors.param(ChatMemory.CONVERSATION_ID, conversationMemoryId))
                .system(systemPrompt)
                .user(userPrompt)
                .stream()
                .chatResponse()
                .flatMap(response -> {
                    TokenUsage usage = TokenUsage.from(response);
                    if (usage.isPositive()) {
                        lastUsage.set(usage);
                    }
                    String chunk = extractChunkText(response);
                    if (chunk == null || chunk.isEmpty()) {
                        return Flux.empty();
                    }
                    assistantContent.append(chunk);
                    return Flux.just(AgentEvent.token(runContext.getRunId(), conversation.getId(), role.code(), chunk));
                })
                .switchIfEmpty(Flux.defer(() -> {
                    assistantContent.append(DEFAULT_EMPTY_MESSAGE);
                    return Flux.just(AgentEvent.token(runContext.getRunId(), conversation.getId(), role.code(), DEFAULT_EMPTY_MESSAGE));
                }));

        Flux<AgentEvent> completionFlux = Flux.defer(() -> {
            long stepLatencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
            TokenUsage usage = lastUsage.get();
            finishOnce(finished, runContext, resolved, conversation, assistantMessage, skillCode,
                    question, assistantContent.toString(), STATUS_COMPLETED, DEFAULT_EMPTY_MESSAGE,
                    null, usage, stepLatencyMs);
            return Flux.just(
                    AgentEvent.agentEnd(runContext.getRunId(), conversation.getId(), resolved,
                            "回答生成完成", stepLatencyMs, usage),
                    AgentEvent.runEnd(runContext.getRunId(), conversation.getId(),
                            STATUS_COMPLETED, runContext.elapsedMs(), runContext.getTotalUsage())
            );
        });

        return Flux.concat(Flux.just(runStartEvent, agentStartEvent), tokenFlux, completionFlux)
                .onErrorResume(ex -> {
                    log.warn("AI 流式对话失败，conversationId={}, runId={}", conversation.getId(), runContext.getRunId(), ex);
                    long stepLatencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
                    TokenUsage usage = lastUsage.get();
                    finishOnce(finished, runContext, resolved, conversation, assistantMessage, skillCode,
                            question, assistantContent.toString(), STATUS_FAILED, DEFAULT_ERROR_MESSAGE,
                            ex.getMessage(), usage, stepLatencyMs);
                    return Flux.just(
                            AgentEvent.error(runContext.getRunId(), conversation.getId(), role.code(), DEFAULT_ERROR_MESSAGE),
                            AgentEvent.runEnd(runContext.getRunId(), conversation.getId(),
                                    STATUS_FAILED, runContext.elapsedMs(), runContext.getTotalUsage())
                    );
                })
                .doOnCancel(() -> {
                    long stepLatencyMs = Math.max(0L, System.currentTimeMillis() - stepStartMs);
                    finishOnce(finished, runContext, resolved, conversation, assistantMessage, skillCode,
                            question, assistantContent.toString(), STATUS_CANCELLED, DEFAULT_CANCELLED_MESSAGE,
                            "用户主动取消", lastUsage.get(), stepLatencyMs);
                });
    }

    private String extractChunkText(ChatResponse response) {
        if (response == null || response.getResult() == null || response.getResult().getOutput() == null) {
            return null;
        }
        return response.getResult().getOutput().getText();
    }

    private void finishOnce(AtomicBoolean finished,
                            AgentTraceService.RunContext runContext,
                            ModelRouter.ResolvedModel resolved,
                            ConversationEntity conversation,
                            ChatMessageEntity assistantMessage,
                            String skillCode,
                            String question,
                            String assistantContent,
                            String status,
                            String fallbackContent,
                            String errorMessage,
                            TokenUsage usage,
                            long stepLatencyMs) {
        if (!finished.compareAndSet(false, true)) {
            return;
        }
        try {
            finishAssistantMessage(conversation, assistantMessage, skillCode, assistantContent, status, fallbackContent, usage);
        } catch (Exception ex) {
            log.error("保存 AI 消息终态失败，messageId={}, status={}", assistantMessage.getId(), status, ex);
        }

        Map<String, Object> stepDetail = new LinkedHashMap<>();
        stepDetail.put("skillCode", skillCode);
        stepDetail.put("configuredProvider", resolved.configuredProvider());
        stepDetail.put("configuredModel", resolved.configuredModel());

        agentTraceService.recordModelStep(
                runContext,
                resolved,
                AgentTraceService.STEP_TYPE_LLM,
                status,
                question,
                assistantContent,
                stepDetail,
                usage,
                stepLatencyMs
        );
        agentTraceService.finishRun(runContext, status, assistantContent, errorMessage);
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
        assistantMessage.setSkillCode(skillCode);
        if (usage != null && usage.isPositive()) {
            assistantMessage.setPromptTokens(usage.promptTokens());
            assistantMessage.setCompletionTokens(usage.completionTokens());
            assistantMessage.setTotalTokens(usage.totalTokens());
        }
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
        // 只接受已加载的技能，未知技能回退到默认技能
        return StringUtils.hasText(normalizedSkillCode) && skillLoader.exists(normalizedSkillCode)
                ? normalizedSkillCode
                : appProperties.getChat().getDefaultSkill();
    }

    private String buildUserPrompt(String question, String studyPlanContext, String errorBookContext) {
        boolean hasStudyPlanContext = StringUtils.hasText(studyPlanContext);
        boolean hasErrorBookContext = StringUtils.hasText(errorBookContext);
        if (!hasStudyPlanContext && !hasErrorBookContext) {
            return question;
        }

        StringBuilder contextPrompt = new StringBuilder();
        if (hasStudyPlanContext) {
            contextPrompt.append("【当前学习计划上下文】\n").append(studyPlanContext.trim()).append("\n\n");
        }
        if (hasErrorBookContext) {
            contextPrompt.append("【当前错题本上下文】\n").append(errorBookContext.trim()).append("\n\n");
        }

        return contextPrompt
                .append("请结合上述")
                .append(hasStudyPlanContext && hasErrorBookContext ? "学习计划和错题本" : hasStudyPlanContext ? "学习计划" : "错题本")
                .append("上下文回答以下问题：\n")
                .append(question)
                .toString();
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
