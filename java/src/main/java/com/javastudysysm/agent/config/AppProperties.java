package com.javastudysysm.agent.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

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

    @Data
    public static class Cors {
        @NotEmpty(message = "app.cors.allowed-origins 不能为空")
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Data
    public static class Qwen {
        @NotBlank(message = "app.qwen.api-key 不能为空，请设置环境变量 AI_DASHSCOPE_API_KEY")
        private String apiKey;

        @NotBlank(message = "app.qwen.model 不能为空")
        private String model;
    }

    @Data
    public static class Chat {
        @Min(value = 1, message = "app.chat.max-history-messages 不能小于 1")
        private Integer maxHistoryMessages = 20;

        @NotBlank(message = "app.chat.assistant-name 不能为空")
        private String assistantName;

        @NotBlank(message = "app.chat.default-skill 不能为空")
        private String defaultSkill;
    }

    @Data
    public static class Auth {
        @NotBlank(message = "app.auth.jwt-secret 不能为空，请设置环境变量 APP_JWT_SECRET 或在 application-local.yml 中配置")
        private String jwtSecret;

        @Min(value = 60, message = "app.auth.jwt-expire-seconds 不能小于 60")
        private Long jwtExpireSeconds;

        @NotBlank(message = "app.auth.redis-key-prefix 不能为空")
        private String redisKeyPrefix;
    }
}
