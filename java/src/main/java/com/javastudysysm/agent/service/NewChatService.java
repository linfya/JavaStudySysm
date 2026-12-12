package com.javastudysysm.agent.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.entity.ChatMessageEntity;
import reactor.core.publisher.Flux;

public interface NewChatService extends IService<ChatMessageEntity> {

    /**
     * 兼容旧版纯文本流接口。
     */
    Flux<String> newChat(ChatStreamRequest request);

    /**
     * 新版结构化多 Agent 事件流接口（含模型路由、步骤耗时、Token 与文本增量）。
     */
    Flux<AgentEvent> streamChatEvents(ChatStreamRequest request);
}
