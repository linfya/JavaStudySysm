package com.javastudysysm.agent.config;
import com.alibaba.cloud.ai.memory.redis.RedissonRedisChatMemoryRepository;

import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RedisMemoryConfig {

    @Value("${spring.data.redis.host}")
    private String host;

    @Value("${spring.data.redis.port}")
    private int port;

    @Value("${spring.data.redis.password}")
    private String password;

    @Bean
    public RedissonRedisChatMemoryRepository redisChatMemoryRepository(){
            return RedissonRedisChatMemoryRepository.builder()
            .host(host)
            .password(password)
            .port(port)
            .database(1)
            .build();
    }



  

}
