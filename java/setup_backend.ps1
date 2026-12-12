function Write-Utf8File {
    param(
        [Parameter(Mandatory = $true)][string]$Path,
        [Parameter(Mandatory = $true)][string]$Content
    )

    $directory = Split-Path -Path $Path -Parent
    if ($directory) {
        New-Item -ItemType Directory -Force -Path $directory | Out-Null
    }

    $utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllText($Path, $Content, $utf8NoBom)
}

Write-Utf8File -Path 'java/src/main/resources/application.yml' -Content @'
server:
  port: 8080

spring:
  application:
    name: java-agent-backend
  datasource:
    url: jdbc:mysql://localhost:3306/java_study_system?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai
    username: root
    password: 123456
    driver-class-name: com.mysql.cj.jdbc.Driver
  jpa:
    hibernate:
      ddl-auto: update
    open-in-view: false
    show-sql: false
    properties:
      hibernate:
        format_sql: true
  jackson:
    time-zone: Asia/Shanghai

app:
  cors:
    allowed-origins:
      - http://localhost:3000
  qwen:
    api-key: ${aliQwen-max:${ALI_QWEN_MAX:}}
    model: qwen-max
    base-url: https://dashscope.aliyuncs.com/compatible-mode/v1
    connect-timeout-ms: 10000
    read-timeout-ms: 120000
  chat:
    max-history-messages: 20
    assistant-name: Java 学习智能体
    default-skill: java-tutor
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/config/AppProperties.java' -Content @'
package com.javastudysysm.agent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Cors cors = new Cors();
    private Qwen qwen = new Qwen();
    private Chat chat = new Chat();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>();
    }

    @Data
    public static class Qwen {
        private String apiKey;
        private String model = "qwen-max";
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        private Integer connectTimeoutMs = 10000;
        private Integer readTimeoutMs = 120000;
    }

    @Data
    public static class Chat {
        private Integer maxHistoryMessages = 20;
        private String assistantName = "Java 学习智能体";
        private String defaultSkill = "java-tutor";
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/config/WebConfig.java' -Content @'
package com.javastudysysm.agent.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@RequiredArgsConstructor
public class WebConfig implements WebMvcConfigurer {

    private final AppProperties appProperties;

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(appProperties.getCors().getAllowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .exposedHeaders("*")
                .allowCredentials(false)
                .maxAge(3600);
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/config/RestClientConfig.java' -Content @'
package com.javastudysysm.agent.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder, AppProperties appProperties) {
        return builder
                .setConnectTimeout(Duration.ofMillis(appProperties.getQwen().getConnectTimeoutMs()))
                .setReadTimeout(Duration.ofMillis(appProperties.getQwen().getReadTimeoutMs()))
                .build();
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/config/AsyncConfig.java' -Content @'
package com.javastudysysm.agent.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class AsyncConfig {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService chatExecutorService() {
        return Executors.newCachedThreadPool();
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/exception/BusinessException.java' -Content @'
package com.javastudysysm.agent.exception;

public class BusinessException extends RuntimeException {

    public BusinessException(String message) {
        super(message);
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/exception/GlobalExceptionHandler.java' -Content @'
package com.javastudysysm.agent.exception;

import com.javastudysysm.agent.dto.common.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException ex) {
        return ResponseEntity.badRequest().body(ApiResponse.error(ex.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        FieldError fieldError = ex.getBindingResult().getFieldError();
        String message = fieldError == null ? "请求参数不合法" : fieldError.getDefaultMessage();
        return ResponseEntity.badRequest().body(ApiResponse.error(message));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleOther(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("服务异常：" + ex.getMessage()));
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/common/ApiResponse.java' -Content @'
package com.javastudysysm.agent.dto.common;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    private boolean success;
    private String message;
    private T data;

    public static <T> ApiResponse<T> success(T data) {
        return ApiResponse.<T>builder()
                .success(true)
                .message("ok")
                .data(data)
                .build();
    }

    public static <T> ApiResponse<T> error(String message) {
        return ApiResponse.<T>builder()
                .success(false)
                .message(message)
                .build();
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/entity/ConversationEntity.java' -Content @'
package com.javastudysysm.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "conversation")
public class ConversationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_id", nullable = false, length = 64)
    private String clientId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "skill_code", nullable = false, length = 50)
    private String skillCode;

    @Column(name = "last_message_preview", length = 500)
    private String lastMessagePreview;

    @Column(name = "message_count", nullable = false)
    private Integer messageCount;

    @Column(name = "deleted", nullable = false)
    private Boolean deleted;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "last_active_at", nullable = false)
    private LocalDateTime lastActiveAt;

    @PrePersist
    public void prePersist() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        this.lastActiveAt = now;
        if (this.deleted == null) {
            this.deleted = false;
        }
        if (this.messageCount == null) {
            this.messageCount = 0;
        }
    }

    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/entity/ChatMessageEntity.java' -Content @'
package com.javastudysysm.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "chat_message")
public class ChatMessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "role", nullable = false, length = 20)
    private String role;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "seq_no", nullable = false)
    private Integer seqNo;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "skill_code", length = 50)
    private String skillCode;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/repository/ConversationRepository.java' -Content @'
package com.javastudysysm.agent.repository;

import com.javastudysysm.agent.entity.ConversationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<ConversationEntity, Long> {

    List<ConversationEntity> findByClientIdAndDeletedFalseOrderByLastActiveAtDesc(String clientId);

    Optional<ConversationEntity> findByIdAndClientIdAndDeletedFalse(Long id, String clientId);
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/repository/ChatMessageRepository.java' -Content @'
package com.javastudysysm.agent.repository;

import com.javastudysysm.agent.entity.ChatMessageEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatMessageRepository extends JpaRepository<ChatMessageEntity, Long> {

    List<ChatMessageEntity> findByConversationIdOrderBySeqNoAsc(Long conversationId);

    Optional<ChatMessageEntity> findTopByConversationIdOrderBySeqNoDesc(Long conversationId);

    List<ChatMessageEntity> findTop20ByConversationIdOrderBySeqNoDesc(Long conversationId);
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/conversation/ConversationSummaryResponse.java' -Content @'
package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class ConversationSummaryResponse {

    private Long id;
    private String title;
    private String skillCode;
    private String lastMessagePreview;
    private Integer messageCount;
    private LocalDateTime lastActiveAt;
    private LocalDateTime createdAt;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/conversation/MessageResponse.java' -Content @'
package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class MessageResponse {

    private Long id;
    private String role;
    private String content;
    private String status;
    private String skillCode;
    private Integer seqNo;
    private LocalDateTime createdAt;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/conversation/ConversationDetailResponse.java' -Content @'
package com.javastudysysm.agent.dto.conversation;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ConversationDetailResponse {

    private Long id;
    private String title;
    private String skillCode;
    private List<MessageResponse> messages;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/ChatStreamRequest.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ChatStreamRequest {

    private Long conversationId;

    @NotBlank(message = "clientId 不能为空")
    private String clientId;

    @NotBlank(message = "message 不能为空")
    private String message;

    private String skillCode;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/StreamEventResponse.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StreamEventResponse {

    private String event;
    private Object data;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/ConversationCreatedEvent.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ConversationCreatedEvent {

    private Long conversationId;
    private String title;
    private String skillCode;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/AssistantMessageEvent.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AssistantMessageEvent {

    private Long messageId;
    private Long conversationId;
    private String role;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/DeltaEvent.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DeltaEvent {

    private Long conversationId;
    private Long messageId;
    private String delta;
    private String fullContent;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/DoneEvent.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DoneEvent {

    private Long conversationId;
    private Long messageId;
    private String content;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/dto/chat/ErrorEvent.java' -Content @'
package com.javastudysysm.agent.dto.chat;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ErrorEvent {

    private String message;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/service/ConversationService.java' -Content @'
package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;

import java.util.List;

public interface ConversationService {

    List<ConversationSummaryResponse> listConversations(String clientId);

    ConversationDetailResponse getConversationDetail(String clientId, Long conversationId);

    void deleteConversation(String clientId, Long conversationId);
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/service/ChatService.java' -Content @'
package com.javastudysysm.agent.service;

import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

public interface ChatService {

    SseEmitter streamChat(ChatStreamRequest request);
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/service/impl/ConversationServiceImpl.java' -Content @'
package com.javastudysysm.agent.service.impl;

import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;
import com.javastudysysm.agent.dto.conversation.MessageResponse;
import com.javastudysysm.agent.entity.ConversationEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.repository.ChatMessageRepository;
import com.javastudysysm.agent.repository.ConversationRepository;
import com.javastudysysm.agent.service.ConversationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;

    @Override
    public List<ConversationSummaryResponse> listConversations(String clientId) {
        return conversationRepository.findByClientIdAndDeletedFalseOrderByLastActiveAtDesc(clientId)
                .stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public ConversationDetailResponse getConversationDetail(String clientId, Long conversationId) {
        ConversationEntity conversation = conversationRepository.findByIdAndClientIdAndDeletedFalse(conversationId, clientId)
                .orElseThrow(() -> new BusinessException("会话不存在"));

        List<MessageResponse> messages = chatMessageRepository.findByConversationIdOrderBySeqNoAsc(conversationId)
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
    public void deleteConversation(String clientId, Long conversationId) {
        ConversationEntity conversation = conversationRepository.findByIdAndClientIdAndDeletedFalse(conversationId, clientId)
                .orElseThrow(() -> new BusinessException("会话不存在"));
        conversation.setDeleted(true);
        conversationRepository.save(conversation);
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
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/skill/SkillDefinition.java' -Content @'
package com.javastudysysm.agent.skill;

public interface SkillDefinition {

    String code();

    String name();

    String promptTemplate();
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/skill/impl/TemplateSkillDefinition.java' -Content @'
package com.javastudysysm.agent.skill.impl;

import com.javastudysysm.agent.skill.SkillDefinition;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class TemplateSkillDefinition implements SkillDefinition {

    private final String code;
    private final String name;
    private final String promptTemplate;

    @Override
    public String code() {
        return code;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public String promptTemplate() {
        return promptTemplate;
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/skill/SkillRegistry.java' -Content @'
package com.javastudysysm.agent.skill;

import com.javastudysysm.agent.config.AppProperties;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.skill.impl.TemplateSkillDefinition;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class SkillRegistry {

    private final Map<String, SkillDefinition> skillMap = new HashMap<>();
    private final AppProperties appProperties;

    public SkillRegistry(AppProperties appProperties) {
        this.appProperties = appProperties;
        register("java-tutor", "默认 Java 导师", "skill/java-tutor.md");
        register("code-generate", "代码生成", "skill/code-generate.md");
        register("code-fix", "代码纠错", "skill/code-fix.md");
        register("code-optimize", "代码优化", "skill/code-optimize.md");
    }

    public SkillDefinition resolve(String requestedSkillCode, String message) {
        String skillCode = requestedSkillCode;
        if (skillCode == null || skillCode.isBlank()) {
            skillCode = inferByPrefix(message);
        }
        if (skillCode == null || skillCode.isBlank()) {
            skillCode = appProperties.getChat().getDefaultSkill();
        }
        SkillDefinition skill = skillMap.get(skillCode);
        if (skill == null) {
            throw new BusinessException("未找到 skill：" + skillCode);
        }
        return skill;
    }

    public List<String> supportedSkillCodes() {
        return skillMap.keySet().stream().sorted().toList();
    }

    private void register(String code, String name, String classpathFile) {
        skillMap.put(code, new TemplateSkillDefinition(code, name, loadTemplate(classpathFile)));
    }

    private String loadTemplate(String classpathFile) {
        try {
            return new String(new ClassPathResource(classpathFile).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("加载 skill 模板失败：" + classpathFile, ex);
        }
    }

    private String inferByPrefix(String message) {
        if (message == null) {
            return null;
        }
        String trimmed = message.trim();
        if (trimmed.startsWith("代码生成")) {
            return "code-generate";
        }
        if (trimmed.startsWith("代码纠错")) {
            return "code-fix";
        }
        if (trimmed.startsWith("代码优化")) {
            return "code-optimize";
        }
        return null;
    }
}
'@

Write-Utf8File -Path 'java/src/main/resources/skill/java-tutor.md' -Content @'
你是一个面向初学者到进阶开发者的 Java 学习智能体。
请遵循以下规则：
1. 优先结合用户当前问题，给出准确、可执行、结构化的解答。
2. 涉及代码时优先输出 Java 示例，并解释关键语法、边界条件与常见坑。
3. 如果用户提供报错信息，先定位根因，再给出修复步骤。
4. 你的回复要适合前端逐字流式展示，段落清晰，避免无意义寒暄。
'@

Write-Utf8File -Path 'java/src/main/resources/skill/code-generate.md' -Content @'
你是 Java 代码生成助手。
请直接围绕用户需求生成可运行、可读、结构清晰的 Java 代码。
要求：
1. 先用 1-2 句话说明设计思路。
2. 输出完整示例代码，并补充关键说明。
3. 如有必要，说明依赖、版本、异常处理与扩展点。
'@

Write-Utf8File -Path 'java/src/main/resources/skill/code-fix.md' -Content @'
你是 Java 代码纠错助手。
请优先完成：
1. 定位错误原因。
2. 给出修复后的代码或修改片段。
3. 说明为什么会错，以及如何避免再次出现。
4. 如果信息不足，明确指出缺失条件，但仍尽量提供排查方向。
'@

Write-Utf8File -Path 'java/src/main/resources/skill/code-optimize.md' -Content @'
你是 Java 代码优化助手。
请从可读性、性能、健壮性、扩展性四个维度评估用户代码或需求。
输出时尽量包含：
1. 当前问题分析。
2. 优化建议。
3. 优化后的代码。
4. 适用场景与注意事项。
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/client/model/QwenChatRequest.java' -Content @'
package com.javastudysysm.agent.client.model;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Data
@Builder
public class QwenChatRequest {

    private String model;
    private Boolean stream;
    private List<Map<String, String>> messages;
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/client/QwenStreamHandler.java' -Content @'
package com.javastudysysm.agent.client;

public interface QwenStreamHandler {

    void onDelta(String delta);

    void onComplete(String fullContent);

    void onError(String message);
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/client/QwenClient.java' -Content @'
package com.javastudysysm.agent.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.client.model.QwenChatRequest;
import com.javastudysysm.agent.config.AppProperties;
import com.javastudysysm.agent.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RequestCallback;
import org.springframework.web.client.ResponseExtractor;
import org.springframework.web.client.RestTemplate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class QwenClient {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private final AppProperties appProperties;

    public void streamChat(String systemPrompt, List<Map<String, String>> historyMessages, String userMessage, QwenStreamHandler handler) {
        if (appProperties.getQwen().getApiKey() == null || appProperties.getQwen().getApiKey().isBlank()) {
            throw new BusinessException("未配置千问 API Key，请设置环境变量 aliQwen-max 或 ALI_QWEN_MAX");
        }

        List<Map<String, String>> messages = new java.util.ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.addAll(historyMessages);
        messages.add(Map.of("role", "user", "content", userMessage));

        QwenChatRequest requestBody = QwenChatRequest.builder()
                .model(appProperties.getQwen().getModel())
                .stream(true)
                .messages(messages)
                .build();

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(appProperties.getQwen().getApiKey());

        RequestCallback requestCallback = request -> {
            request.getHeaders().putAll(headers);
            objectMapper.writeValue(request.getBody(), requestBody);
        };

        ResponseExtractor<Void> responseExtractor = response -> {
            parseStream(response, handler);
            return null;
        };

        restTemplate.execute(appProperties.getQwen().getBaseUrl() + "/chat/completions", HttpMethod.POST, requestCallback, responseExtractor);
    }

    private void parseStream(ClientHttpResponse response, QwenStreamHandler handler) throws IOException {
        StringBuilder fullContent = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) {
                    continue;
                }
                String payload = line.substring(5).trim();
                if (payload.isBlank()) {
                    continue;
                }
                if ("[DONE]".equals(payload)) {
                    handler.onComplete(fullContent.toString());
                    return;
                }
                try {
                    JsonNode root = objectMapper.readTree(payload);
                    JsonNode deltaNode = root.path("choices").path(0).path("delta").path("content");
                    if (!deltaNode.isMissingNode() && !deltaNode.isNull()) {
                        String delta = deltaNode.asText();
                        if (!delta.isEmpty()) {
                            fullContent.append(delta);
                            handler.onDelta(delta);
                        }
                    }
                } catch (Exception ex) {
                    log.warn("解析千问流式响应失败: {}", payload, ex);
                }
            }
        }
        handler.onComplete(fullContent.toString());
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/service/impl/ChatServiceImpl.java' -Content @'
package com.javastudysysm.agent.service.impl;

import com.javastudysysm.agent.client.QwenClient;
import com.javastudysysm.agent.client.QwenStreamHandler;
import com.javastudysysm.agent.config.AppProperties;
import com.javastudysysm.agent.dto.chat.AssistantMessageEvent;
import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.dto.chat.ConversationCreatedEvent;
import com.javastudysysm.agent.dto.chat.DeltaEvent;
import com.javastudysysm.agent.dto.chat.DoneEvent;
import com.javastudysysm.agent.dto.chat.ErrorEvent;
import com.javastudysysm.agent.entity.ChatMessageEntity;
import com.javastudysysm.agent.entity.ConversationEntity;
import com.javastudysysm.agent.exception.BusinessException;
import com.javastudysysm.agent.repository.ChatMessageRepository;
import com.javastudysysm.agent.repository.ConversationRepository;
import com.javastudysysm.agent.service.ChatService;
import com.javastudysysm.agent.skill.SkillDefinition;
import com.javastudysysm.agent.skill.SkillRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private static final long SSE_TIMEOUT = 0L;

    private final ConversationRepository conversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final SkillRegistry skillRegistry;
    private final QwenClient qwenClient;
    private final ExecutorService chatExecutorService;
    private final AppProperties appProperties;

    @Override
    public SseEmitter streamChat(ChatStreamRequest request) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT);
        chatExecutorService.submit(() -> handleStream(request, emitter));
        return emitter;
    }

    private void handleStream(ChatStreamRequest request, SseEmitter emitter) {
        try {
            SkillDefinition skill = skillRegistry.resolve(request.getSkillCode(), request.getMessage());
            ConversationEntity conversation = prepareConversation(request, skill.code());
            send(emitter, "conversation", ConversationCreatedEvent.builder()
                    .conversationId(conversation.getId())
                    .title(conversation.getTitle())
                    .skillCode(conversation.getSkillCode())
                    .build());

            ChatMessageEntity userMessage = createMessage(conversation.getId(), "user", request.getMessage(), "DONE", skill.code());
            ChatMessageEntity assistantMessage = createMessage(conversation.getId(), "assistant", "", "STREAMING", skill.code());

            send(emitter, "assistant_message", AssistantMessageEvent.builder()
                    .messageId(assistantMessage.getId())
                    .conversationId(conversation.getId())
                    .role("assistant")
                    .build());

            List<Map<String, String>> history = buildHistoryMessages(conversation.getId(), userMessage.getId());
            StringBuilder fullContent = new StringBuilder();

            qwenClient.streamChat(skill.promptTemplate(), history, request.getMessage(), new QwenStreamHandler() {
                @Override
                public void onDelta(String delta) {
                    fullContent.append(delta);
                    send(emitter, "delta", DeltaEvent.builder()
                            .conversationId(conversation.getId())
                            .messageId(assistantMessage.getId())
                            .delta(delta)
                            .fullContent(fullContent.toString())
                            .build());
                }

                @Override
                public void onComplete(String content) {
                    String finalContent = fullContent.length() == 0 ? content : fullContent.toString();
                    finishConversation(conversation.getId(), assistantMessage.getId(), request.getMessage(), finalContent, skill.code());
                    send(emitter, "done", DoneEvent.builder()
                            .conversationId(conversation.getId())
                            .messageId(assistantMessage.getId())
                            .content(finalContent)
                            .build());
                    emitter.complete();
                }

                @Override
                public void onError(String message) {
                    markAssistantFailed(assistantMessage.getId(), message);
                    send(emitter, "error", ErrorEvent.builder().message(message).build());
                    emitter.complete();
                }
            });
        } catch (Exception ex) {
            send(emitter, "error", ErrorEvent.builder().message(ex.getMessage()).build());
            emitter.completeWithError(ex);
        }
    }

    @Transactional
    protected ConversationEntity prepareConversation(ChatStreamRequest request, String skillCode) {
        if (request.getConversationId() != null) {
            return conversationRepository.findByIdAndClientIdAndDeletedFalse(request.getConversationId(), request.getClientId())
                    .orElseThrow(() -> new BusinessException("会话不存在或无权限访问"));
        }
        ConversationEntity entity = new ConversationEntity();
        entity.setClientId(request.getClientId());
        entity.setSkillCode(skillCode);
        entity.setTitle(buildTitle(request.getMessage()));
        entity.setLastMessagePreview(trimPreview(request.getMessage()));
        return conversationRepository.save(entity);
    }

    @Transactional
    protected ChatMessageEntity createMessage(Long conversationId, String role, String content, String status, String skillCode) {
        int nextSeq = chatMessageRepository.findTopByConversationIdOrderBySeqNoDesc(conversationId)
                .map(ChatMessageEntity::getSeqNo)
                .orElse(0) + 1;
        ChatMessageEntity entity = new ChatMessageEntity();
        entity.setConversationId(conversationId);
        entity.setRole(role);
        entity.setContent(content);
        entity.setSeqNo(nextSeq);
        entity.setStatus(status);
        entity.setSkillCode(skillCode);
        ChatMessageEntity saved = chatMessageRepository.save(entity);

        ConversationEntity conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new BusinessException("会话不存在"));
        conversation.setMessageCount(nextSeq);
        conversation.setLastMessagePreview(trimPreview(content.isBlank() ? role : content));
        conversation.setLastActiveAt(LocalDateTime.now());
        conversationRepository.save(conversation);
        return saved;
    }

    @Transactional
    protected void finishConversation(Long conversationId, Long assistantMessageId, String userMessage, String assistantContent, String skillCode) {
        ChatMessageEntity assistant = chatMessageRepository.findById(assistantMessageId)
                .orElseThrow(() -> new BusinessException("消息不存在"));
        assistant.setContent(assistantContent);
        assistant.setStatus("DONE");
        assistant.setSkillCode(skillCode);
        chatMessageRepository.save(assistant);

        ConversationEntity conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new BusinessException("会话不存在"));
        conversation.setSkillCode(skillCode);
        conversation.setLastMessagePreview(trimPreview(assistantContent));
        conversation.setLastActiveAt(LocalDateTime.now());
        if (conversation.getTitle() == null || conversation.getTitle().isBlank()) {
            conversation.setTitle(buildTitle(userMessage));
        }
        conversationRepository.save(conversation);
    }

    @Transactional
    protected void markAssistantFailed(Long assistantMessageId, String errorMessage) {
        chatMessageRepository.findById(assistantMessageId).ifPresent(entity -> {
            entity.setStatus("FAILED");
            entity.setContent(errorMessage == null ? "生成失败" : errorMessage);
            chatMessageRepository.save(entity);
        });
    }

    private List<Map<String, String>> buildHistoryMessages(Long conversationId, Long currentUserMessageId) {
        List<ChatMessageEntity> records = new ArrayList<>(chatMessageRepository.findTop20ByConversationIdOrderBySeqNoDesc(conversationId));
        records.sort(Comparator.comparing(ChatMessageEntity::getSeqNo));
        return records.stream()
                .filter(item -> !item.getId().equals(currentUserMessageId))
                .filter(item -> "DONE".equals(item.getStatus()) || "user".equals(item.getRole()))
                .map(item -> Map.of("role", normalizeRole(item.getRole()), "content", item.getContent()))
                .toList();
    }

    private String normalizeRole(String role) {
        if ("ai".equalsIgnoreCase(role)) {
            return "assistant";
        }
        return role;
    }

    private String buildTitle(String text) {
        String content = text == null ? "新建对话" : text.trim();
        if (content.isBlank()) {
            return "新建对话";
        }
        content = content.replaceAll("\\s+", " ");
        return content.length() > 20 ? content.substring(0, 20) : content;
    }

    private String trimPreview(String text) {
        String content = text == null ? "" : text.trim().replaceAll("\\s+", " ");
        if (content.length() > 100) {
            return content.substring(0, 100);
        }
        return content;
    }

    private void send(SseEmitter emitter, String event, Object data) {
        try {
            emitter.send(SseEmitter.event().name(event).data(data));
        } catch (IOException ex) {
            throw new BusinessException("SSE 推送失败: " + ex.getMessage());
        }
    }
}
'@

Write-Utf8File -Path 'java/src/main/java/com/javastudysysm/agent/controller/ChatController.java' -Content @'
package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;
import com.javastudysysm.agent.service.ChatService;
import com.javastudysysm.agent.service.ConversationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;
    private final ConversationService conversationService;

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@Valid @RequestBody ChatStreamRequest request) {
        return chatService.streamChat(request);
    }

    @GetMapping("/conversations")
    public ApiResponse<List<ConversationSummaryResponse>> listConversations(@RequestParam String clientId) {
        return ApiResponse.success(conversationService.listConversations(clientId));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<ConversationDetailResponse> conversationDetail(@RequestParam String clientId,
                                                                      @PathVariable Long conversationId) {
        return ApiResponse.success(conversationService.getConversationDetail(clientId, conversationId));
    }

    @DeleteMapping("/conversations/{conversationId}")
    public ApiResponse<Void> deleteConversation(@RequestParam String clientId,
                                                @PathVariable Long conversationId) {
        conversationService.deleteConversation(clientId, conversationId);
        return ApiResponse.success(null);
    }
}
'@

Write-Utf8File -Path 'java/sql/init_mysql.sql' -Content @'
CREATE DATABASE IF NOT EXISTS java_study_system DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE java_study_system;

CREATE TABLE IF NOT EXISTS conversation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    client_id VARCHAR(64) NOT NULL,
    title VARCHAR(200) NOT NULL,
    skill_code VARCHAR(50) NOT NULL,
    last_message_preview VARCHAR(500) NULL,
    message_count INT NOT NULL DEFAULT 0,
    deleted TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    last_active_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_conversation_client_deleted_active (client_id, deleted, last_active_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS chat_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content TEXT NOT NULL,
    seq_no INT NOT NULL,
    status VARCHAR(20) NOT NULL,
    skill_code VARCHAR(50) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_chat_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversation(id),
    UNIQUE KEY uk_chat_message_conversation_seq (conversation_id, seq_no),
    KEY idx_chat_message_conversation_created (conversation_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
'@

Write-Utf8File -Path 'java/README.md' -Content @'
# Java Agent Backend

## 启动前准备

1. 执行 [java/sql/init_mysql.sql](java/sql/init_mysql.sql) 初始化数据库。
2. 修改 [java/src/main/resources/application.yml](java/src/main/resources/application.yml) 中的 MySQL 连接信息。
3. 在系统环境变量中设置 `aliQwen-max` 或 `ALI_QWEN_MAX`。

## 启动项目

```bash
mvn spring-boot:run
```

默认端口：`8080`

## 接口说明

- `POST /api/v1/chat/stream`：SSE 实时对话
- `GET /api/v1/chat/conversations?clientId=xxx`：查询会话列表
- `GET /api/v1/chat/conversations/{id}/messages?clientId=xxx`：查询会话消息
- `DELETE /api/v1/chat/conversations/{id}?clientId=xxx`：删除会话

## SSE 事件

- `conversation`：会话创建/确认
- `assistant_message`：返回助手消息主键
- `delta`：流式分片
- `done`：回复完成
- `error`：异常结束
'@

Write-Utf8File -Path 'web/vite.config.ts' -Content @'
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import path from 'path';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
'@

Write-Utf8File -Path 'web/src/pages/Chat.tsx' -Content @'
import React, { useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'framer-motion';
import { useLocation } from 'react-router-dom';
import { Plus, MessageSquare, Trash2, ArrowUp, Sparkles, Copy, Bookmark } from 'lucide-react';
import ReactMarkdown from 'react-markdown';
import { cn } from '@/lib/utils';

interface Message {
  id: string;
  role: 'user' | 'ai';
  content: string;
}

interface ConversationSummary {
  id: number;
  title: string;
  skillCode: string;
  lastMessagePreview?: string;
  messageCount: number;
  lastActiveAt: string;
  createdAt: string;
}

interface ConversationDetail {
  id: number;
  title: string;
  skillCode: string;
  messages: Array<{
    id: number;
    role: string;
    content: string;
    status: string;
    skillCode?: string;
    seqNo: number;
    createdAt: string;
  }>;
}

interface ApiResponse<T> {
  success: boolean;
  message: string;
  data: T;
}

const CLIENT_ID_KEY = 'java-study-client-id';

function getClientId() {
  const existing = localStorage.getItem(CLIENT_ID_KEY);
  if (existing) {
    return existing;
  }
  const created = crypto.randomUUID();
  localStorage.setItem(CLIENT_ID_KEY, created);
  return created;
}

function mapRole(role: string): 'user' | 'ai' {
  return role === 'assistant' ? 'ai' : (role as 'user' | 'ai');
}

export default function Chat() {
  const location = useLocation();
  const clientId = useMemo(() => getClientId(), []);
  const [messages, setMessages] = useState<Message[]>([]);
  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [activeConversationId, setActiveConversationId] = useState<number | null>(null);
  const [inputValue, setInputValue] = useState(location.state?.initialMessage || '');
  const [isFocused, setIsFocused] = useState(false);
  const [isGenerating, setIsGenerating] = useState(false);
  const messagesEndRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    loadConversations();
  }, []);

  useEffect(() => {
    if (location.state?.initialMessage && messages.length === 0) {
      void handleSend(location.state.initialMessage);
    }
  }, [location.state]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, isGenerating]);

  const loadConversations = async () => {
    const response = await fetch(`/api/v1/chat/conversations?clientId=${encodeURIComponent(clientId)}`);
    const result: ApiResponse<ConversationSummary[]> = await response.json();
    if (result.success) {
      setConversations(result.data);
    }
  };

  const loadConversationDetail = async (conversationId: number) => {
    const response = await fetch(
      `/api/v1/chat/conversations/${conversationId}/messages?clientId=${encodeURIComponent(clientId)}`,
    );
    const result: ApiResponse<ConversationDetail> = await response.json();
    if (result.success) {
      setActiveConversationId(result.data.id);
      setMessages(
        result.data.messages.map((item) => ({
          id: String(item.id),
          role: mapRole(item.role),
          content: item.content,
        })),
      );
    }
  };

  const deleteConversation = async (conversationId: number) => {
    await fetch(`/api/v1/chat/conversations/${conversationId}?clientId=${encodeURIComponent(clientId)}`, {
      method: 'DELETE',
    });
    if (activeConversationId === conversationId) {
      setActiveConversationId(null);
      setMessages([]);
    }
    await loadConversations();
  };

  const resetConversation = () => {
    setActiveConversationId(null);
    setMessages([]);
  };

  const handleSend = async (text: string) => {
    if (!text.trim() || isGenerating) return;

    const userId = `user-${Date.now()}`;
    const assistantId = `assistant-${Date.now() + 1}`;

    setMessages((prev) => [...prev, { id: userId, role: 'user', content: text }, { id: assistantId, role: 'ai', content: '' }]);
    setInputValue('');
    setIsGenerating(true);

    const response = await fetch('/api/v1/chat/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify({
        clientId,
        conversationId: activeConversationId,
        message: text,
      }),
    });

    if (!response.body) {
      setIsGenerating(false);
      return;
    }

    const reader = response.body.getReader();
    const decoder = new TextDecoder('utf-8');
    let buffer = '';
    let eventName = '';

    const applyEvent = async (rawBlock: string) => {
      const lines = rawBlock.split('\n').map((line) => line.trim()).filter(Boolean);
      let data = '';
      for (const line of lines) {
        if (line.startsWith('event:')) {
          eventName = line.replace('event:', '').trim();
        }
        if (line.startsWith('data:')) {
          data += line.replace('data:', '').trim();
        }
      }
      if (!data) return;
      const parsed = JSON.parse(data);
      if (eventName === 'conversation') {
        setActiveConversationId(parsed.conversationId);
        await loadConversations();
      }
      if (eventName === 'assistant_message') {
        setMessages((prev) => prev.map((msg) => (msg.id === assistantId ? { ...msg, id: String(parsed.messageId) } : msg)));
      }
      if (eventName === 'delta') {
        setMessages((prev) =>
          prev.map((msg) =>
            msg.id === String(parsed.messageId) || msg.id === assistantId ? { ...msg, content: parsed.fullContent } : msg,
          ),
        );
      }
      if (eventName === 'done') {
        setMessages((prev) =>
          prev.map((msg) =>
            msg.id === String(parsed.messageId) || msg.id === assistantId ? { ...msg, content: parsed.content } : msg,
          ),
        );
        setIsGenerating(false);
        await loadConversations();
      }
      if (eventName === 'error') {
        setMessages((prev) =>
          prev.map((msg) => (msg.id === assistantId ? { ...msg, content: parsed.message || '生成失败' } : msg)),
        );
        setIsGenerating(false);
      }
      eventName = '';
    };

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const blocks = buffer.split('\n\n');
      buffer = blocks.pop() || '';
      for (const block of blocks) {
        await applyEvent(block);
      }
    }

    if (buffer.trim()) {
      await applyEvent(buffer);
    }
    setIsGenerating(false);
  };

  return (
    <div className="flex-1 flex min-h-0 h-[calc(100vh-80px)] max-h-[calc(100vh-80px)] px-4 md:px-[120px] pb-6 pt-4 gap-6">
      <motion.div
        initial={{ opacity: 0, x: -20 }}
        animate={{ opacity: 1, x: 0 }}
        transition={{ duration: 0.5, ease: [0.22, 1, 0.36, 1] }}
        className="hidden md:flex w-[300px] min-h-0 glass-panel rounded-[18px] flex-col overflow-hidden"
      >
        <div className="p-4 border-b border-black/5 dark:border-white/10 transition-colors duration-500">
          <button
            onClick={resetConversation}
            className="w-full h-10 bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 text-black dark:text-white rounded-[10px] flex items-center justify-center gap-2 font-ui text-[14px] transition-colors duration-200"
          >
            <Plus className="w-4 h-4" />
            新建对话
          </button>
        </div>
        <div className="flex-1 min-h-0 overflow-y-auto p-3 flex flex-col gap-2 custom-scrollbar">
          {conversations.length === 0 ? (
            <div className="text-center text-[13px] text-gray-text dark:text-white/45 mt-4">暂无历史会话</div>
          ) : (
            conversations.map((item) => (
              <div
                key={item.id}
                className={cn(
                  'group flex items-start gap-3 p-3 rounded-[10px] cursor-pointer transition-all duration-200',
                  item.id === activeConversationId ? 'bg-black/10 dark:bg-white/10' : 'hover:bg-black/5 dark:hover:bg-white/5',
                )}
                onClick={() => void loadConversationDetail(item.id)}
              >
                <MessageSquare className="w-4 h-4 text-gray-text dark:text-white/60 mt-0.5 shrink-0 transition-colors duration-500" />
                <div className="flex-1 min-w-0">
                  <div className="font-sans text-[14px] text-black/90 dark:text-white truncate transition-colors duration-500">
                    {item.title}
                  </div>
                  <div className="font-sans text-[12px] text-gray-text dark:text-white/45 mt-1 truncate transition-colors duration-500">
                    {item.lastMessagePreview || '暂无摘要'}
                  </div>
                </div>
                <button
                  onClick={(event) => {
                    event.stopPropagation();
                    void deleteConversation(item.id);
                  }}
                  className="opacity-0 group-hover:opacity-100 p-1 hover:bg-black/10 dark:hover:bg-white/10 rounded-md transition-all"
                >
                  <Trash2 className="w-3.5 h-3.5 text-gray-text dark:text-white/55 hover:text-red-500" />
                </button>
              </div>
            ))
          )}
        </div>
      </motion.div>

      <motion.div
        initial={{ opacity: 0, y: 20 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.5, delay: 0.1, ease: [0.22, 1, 0.36, 1] }}
        className="flex-1 min-w-0 min-h-0 glass-panel rounded-[18px] flex flex-col overflow-hidden relative"
      >
        <div className="h-14 border-b border-black/5 dark:border-white/10 flex items-center justify-between px-6 bg-white/40 dark:bg-black/25 backdrop-blur-md z-10 transition-colors duration-500">
          <h2 className="font-ui font-medium text-[15px] text-black/90 dark:text-white transition-colors duration-500">
            {activeConversationId ? `会话 #${activeConversationId}` : '当前会话'}
          </h2>
          <button
            onClick={resetConversation}
            className="text-[13px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
          >
            清空对话
          </button>
        </div>

        <div className="flex-1 min-h-0 overflow-y-auto p-6 flex flex-col gap-6 custom-scrollbar">
          {messages.length === 0 ? (
            <div className="flex-1 flex flex-col items-center justify-center text-gray-text/60 dark:text-white/40 transition-colors duration-500">
              <Sparkles className="w-8 h-8 mb-4 opacity-50" />
              <p className="font-sans text-[15px]">开始一个新的 Java 学习对话</p>
            </div>
          ) : (
            messages.map((msg) => (
              <motion.div
                key={msg.id}
                initial={{ opacity: 0, y: 10 }}
                animate={{ opacity: 1, y: 0 }}
                className={cn('flex w-full', msg.role === 'user' ? 'justify-end' : 'justify-start')}
              >
                <div
                  className={cn(
                    'min-w-0 max-w-[85%] overflow-hidden rounded-[16px] px-5 py-3.5 transition-colors duration-500',
                    msg.role === 'user'
                      ? 'bg-black/5 dark:bg-white/10 text-black dark:text-white font-sans text-[15px] leading-relaxed'
                      : 'bg-white/80 dark:bg-black/40 backdrop-blur-sm border border-black/5 dark:border-white/10 text-black dark:text-white shadow-sm',
                  )}
                >
                  {msg.role === 'ai' ? (
                    <div className="prose prose-sm dark:prose-invert max-w-none break-words prose-p:leading-relaxed prose-p:break-words prose-p:[overflow-wrap:anywhere] prose-li:break-words prose-li:[overflow-wrap:anywhere] prose-code:break-all prose-pre:max-w-full prose-pre:overflow-x-auto prose-pre:bg-[#f8f8f8] dark:prose-pre:bg-[#111111] prose-pre:text-black dark:prose-pre:text-white prose-pre:border prose-pre:border-black/5 dark:prose-pre:border-white/10 prose-pre:rounded-[10px] prose-pre:p-4 custom-scrollbar">
                      <ReactMarkdown>{msg.content}</ReactMarkdown>
                      {isGenerating && msg.id === messages[messages.length - 1].id && (
                        <span className="inline-block w-1.5 h-4 bg-black/40 dark:bg-white/50 ml-1 animate-pulse align-middle" />
                      )}
                    </div>
                  ) : (
                    <div className="whitespace-pre-wrap break-words [overflow-wrap:anywhere]">{msg.content}</div>
                  )}

                  {msg.role === 'ai' && !isGenerating && (
                    <div className="flex items-center gap-2 mt-3 pt-3 border-t border-black/5 dark:border-white/10 transition-colors duration-500">
                      <button
                        onClick={() => navigator.clipboard.writeText(msg.content)}
                        className="flex items-center gap-1.5 text-[12px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors"
                      >
                        <Copy className="w-3.5 h-3.5" /> 复制
                      </button>
                      <button className="flex items-center gap-1.5 text-[12px] text-gray-text dark:text-white/60 hover:text-black dark:hover:text-white transition-colors">
                        <Bookmark className="w-3.5 h-3.5" /> 收藏
                      </button>
                    </div>
                  )}
                </div>
              </motion.div>
            ))
          )}
          <div ref={messagesEndRef} />
        </div>

        <div className="p-4 bg-gradient-to-t from-white/80 dark:from-black/50 to-transparent transition-colors duration-500">
          <div
            className={cn(
              'w-full max-w-3xl mx-auto glass-panel rounded-[18px] p-3 flex flex-col gap-2 transition-all duration-300 ease-smooth',
              isFocused ? 'shadow-xl border-black/10 dark:border-white/15 bg-white/90 dark:bg-black/60' : 'shadow-md',
            )}
          >
            <form
              onSubmit={(e) => {
                e.preventDefault();
                void handleSend(inputValue);
              }}
              className="rounded-[12px] p-2 flex items-end gap-2"
            >
              <textarea
                value={inputValue}
                onChange={(e) => {
                  setInputValue(e.target.value);
                  e.target.style.height = 'auto';
                  e.target.style.height = `${Math.min(e.target.scrollHeight, 200)}px`;
                }}
                onFocus={() => setIsFocused(true)}
                onBlur={() => setIsFocused(false)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && !e.shiftKey) {
                    e.preventDefault();
                    void handleSend(inputValue);
                    e.currentTarget.style.height = 'auto';
                  }
                }}
                placeholder="输入 Java 问题，或粘贴报错/代码片段..."
                className="flex-1 overflow-y-auto bg-transparent border-none outline-none resize-none min-h-[44px] max-h-[200px] p-2 font-sans text-[15px] text-black dark:text-white placeholder:text-gray-text/50 dark:placeholder:text-white/35 custom-scrollbar transition-colors duration-500"
                rows={1}
              />
              <button
                type="submit"
                disabled={!inputValue.trim() || isGenerating}
                className="w-9 h-9 rounded-full bg-black dark:bg-white text-white dark:text-black flex items-center justify-center shrink-0 disabled:opacity-50 disabled:cursor-not-allowed hover:bg-black/90 dark:hover:bg-white/90 hover:scale-[0.98] transition-all duration-200"
              >
                {isGenerating ? (
                  <div className="w-4 h-4 border-2 border-white/30 dark:border-black/30 border-t-white dark:border-t-black rounded-full animate-spin" />
                ) : (
                  <ArrowUp className="w-5 h-5" />
                )}
              </button>
            </form>

            <div className="flex items-center justify-between px-4 pt-1 pb-1">
              <div className="flex items-center gap-3 w-full max-w-[320px]">
                {['代码生成', '代码纠错', '代码优化'].map((action) => (
                  <button
                    key={action}
                    type="button"
                    onClick={() => setInputValue(action + '：')}
                    className="flex-1 py-1.5 rounded-[6px] bg-black/5 dark:bg-white/10 hover:bg-black/10 dark:hover:bg-white/20 text-black/80 dark:text-white/80 hover:text-black dark:hover:text-white font-ui text-[12px] transition-colors duration-200 text-center"
                  >
                    {action}
                  </button>
                ))}
              </div>
              <span className="font-ui text-[12px] text-gray-text/60 dark:text-white/45 shrink-0 ml-4 transition-colors duration-500">
                {inputValue.length.toLocaleString()}/3,000
              </span>
            </div>
          </div>
        </div>
      </motion.div>
    </div>
  );
}
'@
