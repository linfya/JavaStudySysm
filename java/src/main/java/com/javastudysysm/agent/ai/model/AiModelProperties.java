package com.javastudysysm.agent.ai.model;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 多厂商大模型与 Agent 角色路由配置（对应 {@code app.ai.*}）。
 */
@Data
@ConfigurationProperties(prefix = "app.ai")
public class AiModelProperties {

    /**
     * 默认模型厂商键名（需在 {@link #providers} 中定义）。
     */
    private String defaultProvider = "dashscope";

    /**
     * 已声明的模型厂商列表，key 为厂商标识（如 dashscope / deepseek / zhipu / moonshot）。
     */
    private Map<String, ProviderConfig> providers = new LinkedHashMap<>();

    /**
     * 按 Agent 角色键名（router / tutor / coder / reviewer / planner / examiner / profiler）配置路由。
     */
    private Map<String, RoleRouteConfig> roles = new LinkedHashMap<>();

    @Data
    public static class ProviderConfig {
        /**
         * 厂商协议类型：{@code dashscope} 或 {@code openai-compatible}。
         */
        private String type = "openai-compatible";
        private String displayName;
        private String baseUrl;
        /**
         * 可选：自定义 chat completions 路径。留空时根据 baseUrl 自动判断。
         */
        private String completionsPath;
        private String apiKey;
        private String defaultModel;
    }

    @Data
    public static class RoleRouteConfig {
        private String provider;
        private String model;
        private Double temperature;
        private String fallbackProvider;
        private String fallbackModel;
    }
}
