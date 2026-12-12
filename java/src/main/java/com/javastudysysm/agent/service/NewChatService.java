package com.javastudysysm.agent.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.entity.ChatMessageEntity;

import reactor.core.publisher.Flux;

public interface NewChatService extends IService<ChatMessageEntity>{

    Flux<String> newChat(ChatStreamRequest request);
}
