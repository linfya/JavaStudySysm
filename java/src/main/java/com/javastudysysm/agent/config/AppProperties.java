package com.javastudysysm.agent.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import org.springframework.boot.autoconfigure.cache.CacheProperties.Redis;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import org.stringtemplate.v4.compiler.CodeGenerator.primary_return;

import java.util.ArrayList;
import java.util.List;

@Data
@Validated
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    @Valid
    private Cors cors = new Cors();

    @Valid
    private Qwen qwen = new Qwen();

    @Valid
    private Chat chat = new Chat();

    @Valid
    private Auth auth = new Auth();

    private Redis redis = new Redis();

    

    @Data
    public static class Cors {
        @NotEmpty(message = "app.cors.allowed-origins 不能为空")
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Data
    public static class Qwen {
        @NotBlank(message = "app.qwen.api-key 不能为空")
        private String apiKey;

        @NotBlank(message = "app.qwen.model 不能为空")
        private String model;

        @NotBlank(message = "app.qwen.base-url 不能为空")
        private String baseUrl;

        @Min(value = 1000, message = "app.qwen.connect-timeout-ms 不能小于 1000")
        private Integer connectTimeoutMs;

        @Min(value = 1000, message = "app.qwen.read-timeout-ms 不能小于 1000")
        private Integer readTimeoutMs;
    }
    
    @Data
    public static class Redis {
        private String host;
        private int port;
        private String password;
    }


    @Data
    public static class Chat {
        @Min(value = 1, message = "app.chat.max-history-messages 不能小于 1")
        private Integer maxHistoryMessages;

        @NotBlank(message = "app.chat.assistant-name 不能为空")
        private String assistantName;

        @NotBlank(message = "app.chat.default-skill 不能为空")
        private String defaultSkill;
    }

    @Data
    public static class Auth {
        @NotBlank(message = "app.auth.jwt-secret 不能为空")
        private String jwtSecret;

        @Min(value = 60, message = "app.auth.jwt-expire-seconds 不能小于 60")
        private Long jwtExpireSeconds;

        @NotBlank(message = "app.auth.redis-key-prefix 不能为空")
        private String redisKeyPrefix;
    }
}
