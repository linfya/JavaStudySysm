package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;

import java.util.List;

public interface ConversationService {

    List<ConversationSummaryResponse> listConversations(Long userId);

    ConversationDetailResponse getConversationDetail(Long userId, Long conversationId);

    void deleteConversation(Long userId, Long conversationId);
}
