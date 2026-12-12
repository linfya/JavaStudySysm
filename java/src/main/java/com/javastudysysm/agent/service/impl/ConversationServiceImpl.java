package com.javastudysysm.agent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;
import com.javastudysysm.agent.dto.conversation.MessageResponse;
import com.javastudysysm.agent.entity.ConversationEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.mapper.ChatMessageMapper;
import com.javastudysysm.agent.mapper.ConversationMapper;
import com.javastudysysm.agent.service.ConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private final ConversationMapper conversationMapper;
    private final ChatMessageMapper chatMessageMapper;

    @Override
    public List<ConversationSummaryResponse> listConversations(Long userId) {
        LambdaQueryWrapper<ConversationEntity> queryWrapper = new LambdaQueryWrapper<ConversationEntity>()
                .eq(ConversationEntity::getUserId, userId)
                .eq(ConversationEntity::getDeleted, false)
                .orderByDesc(ConversationEntity::getLastActiveAt);

        return conversationMapper.selectList(queryWrapper)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public ConversationDetailResponse getConversationDetail(Long userId, Long conversationId) {
        ConversationEntity conversation = getAccessibleConversation(userId, conversationId);

        List<MessageResponse> messages = chatMessageMapper.findByConversationIdOrderBySeqNoAsc(conversationId)
                .stream()
                .map(message -> MessageResponse.builder()
                        .id(message.getId())
                        .role(message.getRole())
                        .content(message.getContent())
                        .status(message.getStatus())
                        .skillCode(message.getSkillCode())
                        .seqNo(message.getSeqNo())
                        .createdAt(message.getCreatedAt())
                        .build())
                .toList();

        return ConversationDetailResponse.builder()
                .id(conversation.getId())
                .title(conversation.getTitle())
                .skillCode(conversation.getSkillCode())
                .messages(messages)
                .build();
    }

    @Override
    @Transactional
    public void deleteConversation(Long userId, Long conversationId) {
        ConversationEntity conversation = getAccessibleConversation(userId, conversationId);
        if (conversationMapper.deleteById(conversation.getId()) != 1) {
            throw new BusinessException("删除会话失败");
        }
    }

    private ConversationEntity getAccessibleConversation(Long userId, Long conversationId) {
        LambdaQueryWrapper<ConversationEntity> queryWrapper = new LambdaQueryWrapper<ConversationEntity>()
                .eq(ConversationEntity::getId, conversationId)
                .eq(ConversationEntity::getUserId, userId)
                .eq(ConversationEntity::getDeleted, false)
                .last("LIMIT 1");
        ConversationEntity conversation = conversationMapper.selectOne(queryWrapper);
        if (conversation == null) {
            throw new BusinessException("会话不存在");
        }
        return conversation;
    }

    private ConversationSummaryResponse toSummary(ConversationEntity entity) {
        return ConversationSummaryResponse.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .skillCode(entity.getSkillCode())
                .lastMessagePreview(entity.getLastMessagePreview())
                .messageCount(entity.getMessageCount())
                .lastActiveAt(entity.getLastActiveAt())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
