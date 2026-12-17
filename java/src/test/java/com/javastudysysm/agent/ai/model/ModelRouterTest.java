package com.javastudysysm.agent.ai.model;

import com.javastudysysm.agent.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.model.ChatModel;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ModelRouterTest {

    @Test
    void shouldRouteToPreferredMultiProvidersWhenActive() {
        AiModelProperties props = buildSampleProperties();
        AppProperties appProps = buildAppProperties();
        ChatModel qwenMock = Mockito.mock(ChatModel.class);
        ChatModel deepSeekMock = Mockito.mock(ChatModel.class);

        Map<String, ModelRouter.RegisteredProvider> active = new LinkedHashMap<>();
        active.put("dashscope", new ModelRouter.RegisteredProvider("dashscope", "通义千问", "dashscope", "qwen-max", qwenMock));
        active.put("deepseek", new ModelRouter.RegisteredProvider("deepseek", "DeepSeek", "openai-compatible", "deepseek-chat", deepSeekMock));

        ModelRouter router = new ModelRouter(props, appProps, null, active);

        ModelRouter.ResolvedModel coder = router.resolve(AgentRole.CODER);
        assertThat(coder.provider()).isEqualTo("deepseek");
        assertThat(coder.model()).isEqualTo("deepseek-chat");
        assertThat(coder.fallbackUsed()).isFalse();
        assertThat(coder.chatModel()).isSameAs(deepSeekMock);
        // 验证按角色缓存，重复解析返回同一实例
        assertThat(router.resolve(AgentRole.CODER)).isSameAs(coder);

        ModelRouter.ResolvedModel tutor = router.resolve(AgentRole.TUTOR);
        assertThat(tutor.provider()).isEqualTo("dashscope");
        assertThat(tutor.model()).isEqualTo("qwen-max");
        assertThat(tutor.fallbackUsed()).isFalse();
        assertThat(tutor.chatModel()).isSameAs(qwenMock);

        ModelRouter.ModelCatalogSnapshot snapshot = router.getCatalogSnapshot();
        assertThat(snapshot.providers()).hasSize(2);
        assertThat(snapshot.roles()).hasSize(AgentRole.values().length);
    }

    @Test
    void shouldFallbackToDashScopeWhenPreferredProviderNotActive() {
        AiModelProperties props = buildSampleProperties();
        AppProperties appProps = buildAppProperties();
        ChatModel qwenMock = Mockito.mock(ChatModel.class);

        Map<String, ModelRouter.RegisteredProvider> active = new LinkedHashMap<>();
        active.put("dashscope", new ModelRouter.RegisteredProvider("dashscope", "通义千问", "dashscope", "qwen-max", qwenMock));

        ModelRouter router = new ModelRouter(props, appProps, null, active);

        ModelRouter.ResolvedModel coder = router.resolve(AgentRole.CODER);
        assertThat(coder.provider()).isEqualTo("dashscope");
        assertThat(coder.model()).isEqualTo("qwen-max");
        assertThat(coder.configuredProvider()).isEqualTo("deepseek");
        assertThat(coder.fallbackUsed()).isTrue();
    }

    private AiModelProperties buildSampleProperties() {
        AiModelProperties props = new AiModelProperties();
        props.setDefaultProvider("dashscope");

        AiModelProperties.ProviderConfig qwen = new AiModelProperties.ProviderConfig();
        qwen.setType("dashscope");
        qwen.setDisplayName("通义千问");
        qwen.setDefaultModel("qwen-max");

        AiModelProperties.ProviderConfig deepseek = new AiModelProperties.ProviderConfig();
        deepseek.setType("openai-compatible");
        deepseek.setDisplayName("DeepSeek");
        deepseek.setBaseUrl("https://api.deepseek.com");
        deepseek.setDefaultModel("deepseek-chat");

        props.getProviders().put("dashscope", qwen);
        props.getProviders().put("deepseek", deepseek);

        AiModelProperties.RoleRouteConfig tutorRoute = new AiModelProperties.RoleRouteConfig();
        tutorRoute.setProvider("dashscope");
        tutorRoute.setModel("qwen-max");
        props.getRoles().put("tutor", tutorRoute);

        AiModelProperties.RoleRouteConfig coderRoute = new AiModelProperties.RoleRouteConfig();
        coderRoute.setProvider("deepseek");
        coderRoute.setModel("deepseek-chat");
        coderRoute.setFallbackProvider("dashscope");
        coderRoute.setFallbackModel("qwen-max");
        props.getRoles().put("coder", coderRoute);
        return props;
    }

    private AppProperties buildAppProperties() {
        AppProperties appProps = new AppProperties();
        appProps.getQwen().setModel("qwen-max");
        return appProps;
    }
}
