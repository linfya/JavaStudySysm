package com.javastudysysm.agent.config;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.memory.redis.RedissonRedisChatMemoryRepository;
import com.javastudysysm.agent.tool.ChatSkillTools;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class NewChatConfig {

    private final AppProperties appProperties;
    private final ChatSkillTools chatSkillTools;


    @Bean(name = "qwen")
    public ChatModel qwenChatModel(){
        return DashScopeChatModel.builder()
        .dashScopeApi(DashScopeApi.builder().apiKey(appProperties.getQwen().getApiKey()).build())
        .build();
    }


    @Bean(name = "springAiQwenClient")
    public ChatClient qwenChatClient(@Qualifier("qwen") ChatModel qwenChatModel,
        RedissonRedisChatMemoryRepository redisChatMemoryRepository){

            MessageWindowChatMemory build = MessageWindowChatMemory.builder()
            .chatMemoryRepository(redisChatMemoryRepository)
            .maxMessages(10)
            .build();



        return ChatClient.builder(qwenChatModel)
            .defaultOptions(ChatOptions.builder().model(appProperties.getQwen().getModel()).build())
            .defaultTools(chatSkillTools)
            .defaultAdvisors(MessageChatMemoryAdvisor.builder(build).build())
            .build();
    }





    

}
