package com.javastudysysm.agent.config;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.memory.redis.RedissonRedisChatMemoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * AI 客户端配置。
 * <ul>
 *     <li>{@code springAiQwenClient}：对话专用，带按会话隔离的 Redis 记忆（调用方必须传 conversationId）。</li>
 *     <li>{@code qwenTaskClient}：一次性结构化任务专用（学习计划生成、练习批改等），不带记忆、不带工具，
 *     避免不同用户的请求串进同一份默认记忆。</li>
 * </ul>
 */
@Configuration
@RequiredArgsConstructor
public class NewChatConfig {

    private final AppProperties appProperties;

    @Bean(name = "qwen")
    public ChatModel qwenChatModel() {
        return DashScopeChatModel.builder()
                .dashScopeApi(DashScopeApi.builder().apiKey(appProperties.getQwen().getApiKey()).build())
                .build();
    }

    @Bean(name = "springAiQwenClient")
    public ChatClient qwenChatClient(@Qualifier("qwen") ChatModel qwenChatModel,
                                     RedissonRedisChatMemoryRepository redisChatMemoryRepository) {
        MessageWindowChatMemory chatMemory = MessageWindowChatMemory.builder()
                .chatMemoryRepository(redisChatMemoryRepository)
                .maxMessages(appProperties.getChat().getMaxHistoryMessages())
                .build();

        return ChatClient.builder(qwenChatModel)
                .defaultOptions(ChatOptions.builder().model(appProperties.getQwen().getModel()).build())
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                .build();
    }

    @Bean(name = "qwenTaskClient")
    public ChatClient qwenTaskClient(@Qualifier("qwen") ChatModel qwenChatModel) {
        return ChatClient.builder(qwenChatModel)
                .defaultOptions(ChatOptions.builder().model(appProperties.getQwen().getModel()).build())
                .build();
    }
}
