package com.javastudysysm.agent.ai.model;

import com.alibaba.cloud.ai.dashscope.api.DashScopeApi;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatModel;
import com.alibaba.cloud.ai.dashscope.chat.DashScopeChatOptions;
import com.javastudysysm.agent.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * 多厂商模型路由器。
 * <p>
 * 负责将不同模型厂商（阿里云 DashScope、DeepSeek、智谱 GLM、Kimi 或任意 OpenAI 兼容端点）统一封装为
 * {@link ChatModel}，按 {@link AgentRole} 解析对应的模型客户端；当首选厂商未配置 API Key 时，自动降级到
 * 角色的 fallback 或默认厂商，并把最终命中的厂商/模型信息暴露给追踪系统与前端可视化面板。
 */
@Slf4j
@Component
public class ModelRouter {

    private static final String TYPE_DASHSCOPE = "dashscope";
    private static final Pattern VERSIONED_BASE_URL = Pattern.compile(".*/v\\d+/?$");

    private final AiModelProperties properties;
    private final AppProperties appProperties;
    private final ChatMemory chatMemory;
    private final Map<String, RegisteredProvider> activeProviders = new LinkedHashMap<>();
    private final Map<AgentRole, ResolvedModel> resolvedCache = new ConcurrentHashMap<>();

    public ModelRouter(AiModelProperties properties, AppProperties appProperties, ChatMemory chatMemory) {
        this.properties = properties;
        this.appProperties = appProperties;
        this.chatMemory = chatMemory;
        initProviders();
    }

    /**
     * 测试专用构造器：允许直接注入 Mock 的厂商 ChatModel，无需真实联网。
     */
    ModelRouter(AiModelProperties properties,
                AppProperties appProperties,
                ChatMemory chatMemory,
                Map<String, RegisteredProvider> activeProviders) {
        this.properties = properties;
        this.appProperties = appProperties;
        this.chatMemory = chatMemory;
        this.activeProviders.putAll(activeProviders);
    }

    private void initProviders() {
        Map<String, AiModelProperties.ProviderConfig> configured = properties.getProviders();
        if (configured != null) {
            for (Map.Entry<String, AiModelProperties.ProviderConfig> entry : configured.entrySet()) {
                String providerKey = entry.getKey();
                AiModelProperties.ProviderConfig cfg = entry.getValue();
                if (cfg == null || !StringUtils.hasText(cfg.getApiKey())) {
                    log.info("模型厂商 [{}] 未配置 API Key，已跳过激活（相关角色将自动回退）", providerKey);
                    continue;
                }
                try {
                    ChatModel model = createChatModel(providerKey, cfg);
                    String displayName = StringUtils.hasText(cfg.getDisplayName()) ? cfg.getDisplayName() : providerKey;
                    activeProviders.put(providerKey, new RegisteredProvider(
                            providerKey,
                            displayName,
                            normalizeType(cfg.getType()),
                            cfg.getDefaultModel(),
                            model
                    ));
                    log.info("已激活模型厂商 [{}] ({})，默认模型={}", providerKey, displayName, cfg.getDefaultModel());
                } catch (Exception ex) {
                    log.error("初始化模型厂商 [{}] 失败，将跳过该厂商", providerKey, ex);
                }
            }
        }

        // 兜底兼容：若 app.ai.providers.dashscope 未配置，回退使用旧的 app.qwen 配置
        if (activeProviders.isEmpty() && appProperties != null && appProperties.getQwen() != null
                && StringUtils.hasText(appProperties.getQwen().getApiKey())) {
            DashScopeChatModel fallbackQwen = DashScopeChatModel.builder()
                    .dashScopeApi(DashScopeApi.builder().apiKey(appProperties.getQwen().getApiKey()).build())
                    .build();
            activeProviders.put("dashscope", new RegisteredProvider(
                    "dashscope",
                    "阿里云通义千问 (DashScope)",
                    TYPE_DASHSCOPE,
                    appProperties.getQwen().getModel(),
                    fallbackQwen
            ));
            log.info("已使用 app.qwen 配置激活兜底模型厂商 [dashscope]");
        }
    }

    private ChatModel createChatModel(String providerKey, AiModelProperties.ProviderConfig cfg) {
        String type = normalizeType(cfg.getType());
        if (TYPE_DASHSCOPE.equals(type)) {
            return DashScopeChatModel.builder()
                    .dashScopeApi(DashScopeApi.builder().apiKey(cfg.getApiKey().trim()).build())
                    .build();
        }

        if (!StringUtils.hasText(cfg.getBaseUrl())) {
            throw new IllegalArgumentException("OpenAI 兼容厂商 [" + providerKey + "] 必须配置 base-url");
        }
        String baseUrl = cfg.getBaseUrl().trim();
        OpenAiApi.Builder apiBuilder = OpenAiApi.builder()
                .baseUrl(baseUrl)
                .apiKey(cfg.getApiKey().trim());

        if (StringUtils.hasText(cfg.getCompletionsPath())) {
            apiBuilder.completionsPath(cfg.getCompletionsPath().trim());
        } else if (VERSIONED_BASE_URL.matcher(baseUrl).matches()) {
            // base-url 已包含 /v1 或 /v4 等版本路径（如智谱 / Kimi），避免拼出 /v4/v1/chat/completions
            apiBuilder.completionsPath("/chat/completions");
        }

        OpenAiChatOptions.Builder defaultOptions = OpenAiChatOptions.builder().streamUsage(true);
        if (StringUtils.hasText(cfg.getDefaultModel())) {
            defaultOptions.model(cfg.getDefaultModel().trim());
        }
        return OpenAiChatModel.builder()
                .openAiApi(apiBuilder.build())
                .defaultOptions(defaultOptions.build())
                .build();
    }

    /**
     * 按 Agent 角色解析实际使用的模型客户端（按角色缓存，避免每次请求重复构建 ChatClient）。
     */
    public ResolvedModel resolve(AgentRole role) {
        return resolvedCache.computeIfAbsent(role, this::doResolve);
    }

    private ResolvedModel doResolve(AgentRole role) {
        AiModelProperties.RoleRouteConfig route = properties.getRoles() != null
                ? properties.getRoles().get(role.code())
                : null;

        String preferredProvider = route != null && StringUtils.hasText(route.getProvider())
                ? route.getProvider().trim()
                : properties.getDefaultProvider();
        String preferredModel = route != null ? trimToNull(route.getModel()) : null;
        Double temperature = route != null ? route.getTemperature() : null;

        // 1. 优先命中角色指定厂商
        RegisteredProvider target = activeProviders.get(preferredProvider);
        boolean fallbackUsed = false;
        String resolvedModelName = preferredModel;

        // 2. 若未激活，尝试角色级 fallback
        if (target == null && route != null && StringUtils.hasText(route.getFallbackProvider())) {
            target = activeProviders.get(route.getFallbackProvider().trim());
            if (target != null) {
                fallbackUsed = true;
                resolvedModelName = trimToNull(route.getFallbackModel());
            }
        }

        // 3. 仍未激活，尝试全局默认厂商
        if (target == null && StringUtils.hasText(properties.getDefaultProvider())) {
            target = activeProviders.get(properties.getDefaultProvider().trim());
            if (target != null) {
                fallbackUsed = !properties.getDefaultProvider().trim().equals(preferredProvider);
                resolvedModelName = null;
            }
        }

        // 4. 最后回退到任意一个已激活的厂商
        if (target == null && !activeProviders.isEmpty()) {
            target = activeProviders.values().iterator().next();
            fallbackUsed = true;
            resolvedModelName = null;
        }

        if (target == null) {
            throw new IllegalStateException("没有可用的 AI 模型厂商，请至少配置一个 API Key（如 AI_DASHSCOPE_API_KEY）");
        }

        if (!StringUtils.hasText(resolvedModelName)) {
            resolvedModelName = StringUtils.hasText(target.defaultModel())
                    ? target.defaultModel()
                    : appProperties.getQwen().getModel();
        }

        ChatOptions options = buildOptions(target.type(), resolvedModelName, temperature);
        ChatClient taskClient = ChatClient.builder(target.chatModel())
                .defaultOptions(options)
                .build();

        ChatClient.Builder chatBuilder = ChatClient.builder(target.chatModel())
                .defaultOptions(options);
        if (chatMemory != null) {
            chatBuilder.defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build());
        }
        ChatClient chatClient = chatBuilder.build();

        return new ResolvedModel(
                role,
                target.key(),
                target.displayName(),
                resolvedModelName,
                preferredProvider,
                preferredModel,
                fallbackUsed,
                target.chatModel(),
                taskClient,
                chatClient
        );
    }

    /**
     * 导出所有厂商状态及各 Agent 角色路由快照，供监控接口与前端展示。
     */
    public ModelCatalogSnapshot getCatalogSnapshot() {
        List<ProviderStatus> providerStatuses = new ArrayList<>();
        Map<String, AiModelProperties.ProviderConfig> configured = properties.getProviders();
        if (configured != null) {
            for (Map.Entry<String, AiModelProperties.ProviderConfig> entry : configured.entrySet()) {
                String key = entry.getKey();
                AiModelProperties.ProviderConfig cfg = entry.getValue();
                boolean active = activeProviders.containsKey(key);
                providerStatuses.add(new ProviderStatus(
                        key,
                        cfg != null && StringUtils.hasText(cfg.getDisplayName()) ? cfg.getDisplayName() : key,
                        cfg != null ? normalizeType(cfg.getType()) : "openai-compatible",
                        cfg != null ? cfg.getDefaultModel() : null,
                        active
                ));
            }
        }

        List<RoleRouteSnapshot> roleRoutes = new ArrayList<>();
        for (AgentRole role : AgentRole.values()) {
            if (activeProviders.isEmpty()) {
                roleRoutes.add(new RoleRouteSnapshot(
                        role.code(), role.displayName(), role.responsibility(),
                        null, null, null, false
                ));
            } else {
                ResolvedModel resolved = resolve(role);
                roleRoutes.add(new RoleRouteSnapshot(
                        role.code(),
                        role.displayName(),
                        role.responsibility(),
                        resolved.provider(),
                        resolved.providerDisplayName(),
                        resolved.model(),
                        resolved.fallbackUsed()
                ));
            }
        }

        return new ModelCatalogSnapshot(properties.getDefaultProvider(), providerStatuses, roleRoutes);
    }

    private ChatOptions buildOptions(String providerType, String model, Double temperature) {
        if (TYPE_DASHSCOPE.equals(providerType)) {
            DashScopeChatOptions options = new DashScopeChatOptions();
            options.setModel(model);
            if (temperature != null) {
                options.setTemperature(temperature);
            }
            return options;
        }
        OpenAiChatOptions.Builder builder = OpenAiChatOptions.builder()
                .model(model)
                .streamUsage(true);
        if (temperature != null) {
            builder.temperature(temperature);
        }
        return builder.build();
    }

    private String normalizeType(String type) {
        return StringUtils.hasText(type) ? type.trim().toLowerCase(Locale.ROOT) : "openai-compatible";
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    record RegisteredProvider(String key, String displayName, String type, String defaultModel, ChatModel chatModel) {
    }

    public record ResolvedModel(
            AgentRole role,
            String provider,
            String providerDisplayName,
            String model,
            String configuredProvider,
            String configuredModel,
            boolean fallbackUsed,
            ChatModel chatModel,
            ChatClient taskClient,
            ChatClient chatClient
    ) {
    }

    public record ProviderStatus(
            String provider,
            String displayName,
            String type,
            String defaultModel,
            boolean active
    ) {
    }

    public record RoleRouteSnapshot(
            String role,
            String displayName,
            String responsibility,
            String activeProvider,
            String activeProviderName,
            String activeModel,
            boolean fallbackUsed
    ) {
    }

    public record ModelCatalogSnapshot(
            String defaultProvider,
            List<ProviderStatus> providers,
            List<RoleRouteSnapshot> roles
    ) {
    }
}
