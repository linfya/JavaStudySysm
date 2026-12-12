package com.javastudysysm.agent.config;

import com.alibaba.cloud.ai.memory.redis.RedissonRedisChatMemoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 公共基础设施配置：提供基于 Redis 的滑动窗口对话记忆，供 {@link com.javastudysysm.agent.ai.model.ModelRouter} 复用。
 */
@Configuration
@RequiredArgsConstructor
public class NewChatConfig {

    private final AppProperties appProperties;

    @Bean
    public ChatMemory chatMemory(RedissonRedisChatMemoryRepository redisChatMemoryRepository) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(redisChatMemoryRepository)
                .maxMessages(appProperties.getChat().getMaxHistoryMessages())
                .build();
    }
}
