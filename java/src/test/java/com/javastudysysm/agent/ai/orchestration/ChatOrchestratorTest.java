package com.javastudysysm.agent.ai.orchestration;

import com.javastudysysm.agent.ai.agents.ProfilerAgent;
import com.javastudysysm.agent.ai.agents.ReviewResult;
import com.javastudysysm.agent.ai.agents.ReviewerAgent;
import com.javastudysysm.agent.ai.agents.RouteDecision;
import com.javastudysysm.agent.ai.agents.RouterAgent;
import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.prompt.SkillLoader;
import com.javastudysysm.agent.ai.tools.LearnerContextTools;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatOrchestratorTest {

    @Test
    void shouldRunCoderReviewerRevisionLoopWhenFirstRoundRejected() throws Exception {
        RouterAgent routerAgent = Mockito.mock(RouterAgent.class);
        ReviewerAgent reviewerAgent = Mockito.mock(ReviewerAgent.class);
        ProfilerAgent profilerAgent = Mockito.mock(ProfilerAgent.class);
        ModelRouter modelRouter = Mockito.mock(ModelRouter.class);
        LearnerContextTools tools = Mockito.mock(LearnerContextTools.class);
        AgentTraceService traceService = new AgentTraceService(
                Mockito.mock(com.javastudysysm.agent.mapper.AgentRunMapper.class),
                Mockito.mock(com.javastudysysm.agent.mapper.AgentStepMapper.class),
                new com.fasterxml.jackson.databind.ObjectMapper()
        );
        SkillLoader skillLoader = new SkillLoader();
        skillLoader.load();

        ChatModel coderChatModel = Mockito.mock(ChatModel.class);
        when(coderChatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("初稿代码（缺少空指针检查）")))));
        when(coderChatModel.stream(any(Prompt.class)))
                .thenReturn(Flux.just(
                        new ChatResponse(List.of(new Generation(new AssistantMessage("修订版：")))),
                        new ChatResponse(List.of(new Generation(new AssistantMessage("已补齐 Objects.requireNonNull 检查"))))
                ));

        ModelRouter.ResolvedModel routerResolved = mockResolved(AgentRole.ROUTER, "dashscope", "qwen-turbo", null);
        ModelRouter.ResolvedModel coderResolved = mockResolved(AgentRole.CODER, "deepseek", "deepseek-chat", coderChatModel);
        ModelRouter.ResolvedModel reviewerResolved = mockResolved(AgentRole.REVIEWER, "zhipu", "glm-4-plus", null);

        when(modelRouter.resolve(AgentRole.ROUTER)).thenReturn(routerResolved);
        when(modelRouter.resolve(AgentRole.CODER)).thenReturn(coderResolved);
        when(modelRouter.resolve(AgentRole.REVIEWER)).thenReturn(reviewerResolved);

        RouteDecision decision = new RouteDecision(RouteDecision.Intent.CODE, "generate", true, "需要生成 Java 代码并审查", "写一个线程安全单例");
        when(routerAgent.route(any(), anyString(), any(), any()))
                .thenReturn(new RouterAgent.RoutingOutcome(decision, routerResolved, new TokenUsage(20, 10, 30), 120L, true));

        ReviewResult rejected = new ReviewResult(false, 62, "缺少空指针边界校验", List.of("入参未判空"), "请使用 Objects.requireNonNull 校验参数");
        when(reviewerAgent.review(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(new ReviewerAgent.ReviewOutcome(rejected, reviewerResolved, new TokenUsage(40, 25, 65), 210L, false));

        ChatMemory chatMemory = Mockito.mock(ChatMemory.class);
        when(chatMemory.get(anyString())).thenReturn(List.of());
        AsyncTaskExecutor executor = new SimpleAsyncTaskExecutor();
        ChatOrchestrator orchestrator = new ChatOrchestrator(
                routerAgent, reviewerAgent, profilerAgent, modelRouter, skillLoader, tools, traceService, chatMemory, executor
        );

        AtomicReference<String> persistedContent = new AtomicReference<>();
        ChatOrchestrator.OrchestrationRequest req = new ChatOrchestrator.OrchestrationRequest(
                1L, 100L, 200L, "mem:1:100", "auto", "写一个工具类", null, null
        );

        List<AgentEvent> events = orchestrator.orchestrate(req, (skill, content, status, fallback, usage) -> persistedContent.set(content))
                .collectList()
                .block();

        assertThat(events).isNotNull();
        assertThat(events).extracting(AgentEvent::type)
                .containsSubsequence(
                        AgentEvent.TYPE_RUN_START,
                        AgentEvent.TYPE_AGENT_START,
                        AgentEvent.TYPE_AGENT_END,
                        AgentEvent.TYPE_AGENT_START,
                        AgentEvent.TYPE_AGENT_END,
                        AgentEvent.TYPE_AGENT_START,
                        AgentEvent.TYPE_AGENT_END,
                        AgentEvent.TYPE_AGENT_START,
                        AgentEvent.TYPE_TOKEN,
                        AgentEvent.TYPE_AGENT_END,
                        AgentEvent.TYPE_RUN_END
                );

        // 验证三家不同厂商模型都出现在协作时间线中
        assertThat(events).extracting(AgentEvent::provider)
                .contains("dashscope", "deepseek", "zhipu");
        assertThat(persistedContent.get()).isEqualTo("修订版：已补齐 Objects.requireNonNull 检查");

        // 验证 Redis 对话记忆只写入一次，且写入的是第 2 轮修订定稿而非第 1 轮被否决初稿
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Message>> memCaptor = ArgumentCaptor.forClass(List.class);
        verify(chatMemory, times(1)).add(eq("mem:1:100"), memCaptor.capture());
        assertThat(memCaptor.getValue()).hasSize(2);
        assertThat(memCaptor.getValue().get(1).getText()).isEqualTo("修订版：已补齐 Objects.requireNonNull 检查");
    }

    @Test
    void shouldSkipSecondRoundWhenReviewerApprovesFirstDraft() throws Exception {
        RouterAgent routerAgent = Mockito.mock(RouterAgent.class);
        ReviewerAgent reviewerAgent = Mockito.mock(ReviewerAgent.class);
        ProfilerAgent profilerAgent = Mockito.mock(ProfilerAgent.class);
        ModelRouter modelRouter = Mockito.mock(ModelRouter.class);
        LearnerContextTools tools = Mockito.mock(LearnerContextTools.class);
        AgentTraceService traceService = new AgentTraceService(
                Mockito.mock(com.javastudysysm.agent.mapper.AgentRunMapper.class),
                Mockito.mock(com.javastudysysm.agent.mapper.AgentStepMapper.class),
                new com.fasterxml.jackson.databind.ObjectMapper()
        );
        SkillLoader skillLoader = new SkillLoader();
        skillLoader.load();

        ChatModel coderChatModel = Mockito.mock(ChatModel.class);
        when(coderChatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("一次性高质量通过代码")))));

        ModelRouter.ResolvedModel routerResolved = mockResolved(AgentRole.ROUTER, "dashscope", "qwen-turbo", null);
        ModelRouter.ResolvedModel coderResolved = mockResolved(AgentRole.CODER, "deepseek", "deepseek-chat", coderChatModel);
        ModelRouter.ResolvedModel reviewerResolved = mockResolved(AgentRole.REVIEWER, "zhipu", "glm-4-plus", null);

        when(modelRouter.resolve(AgentRole.ROUTER)).thenReturn(routerResolved);
        when(modelRouter.resolve(AgentRole.CODER)).thenReturn(coderResolved);
        when(modelRouter.resolve(AgentRole.REVIEWER)).thenReturn(reviewerResolved);

        RouteDecision decision = new RouteDecision(RouteDecision.Intent.CODE, "fix", true, "代码排错", "修复 NPE");
        when(routerAgent.route(any(), anyString(), any(), any()))
                .thenReturn(new RouterAgent.RoutingOutcome(decision, routerResolved, TokenUsage.ZERO, 0L, false));

        ReviewResult approved = new ReviewResult(true, 95, "逻辑严谨，审查通过", List.of(), "");
        when(reviewerAgent.review(anyString(), anyString(), anyString(), anyInt()))
                .thenReturn(new ReviewerAgent.ReviewOutcome(approved, reviewerResolved, TokenUsage.ZERO, 150L, false));

        ChatMemory chatMemory = Mockito.mock(ChatMemory.class);
        when(chatMemory.get(anyString())).thenReturn(List.of());
        ChatOrchestrator orchestrator = new ChatOrchestrator(
                routerAgent, reviewerAgent, profilerAgent, modelRouter, skillLoader, tools, traceService, chatMemory, new SimpleAsyncTaskExecutor()
        );

        AtomicReference<String> persistedContent = new AtomicReference<>();
        List<AgentEvent> events = orchestrator.orchestrate(
                new ChatOrchestrator.OrchestrationRequest(1L, 101L, 201L, "mem:1:101", "code-fix", "修复空指针", null, null),
                (skill, content, status, fallback, usage) -> persistedContent.set(content)
        ).collectList().block();

        assertThat(events).isNotNull();
        long coderStarts = events.stream()
                .filter(e -> AgentEvent.TYPE_AGENT_START.equals(e.type()) && "coder".equals(e.agent()))
                .count();
        assertThat(coderStarts).isEqualTo(1);
        assertThat(persistedContent.get()).isEqualTo("一次性高质量通过代码");
    }

    private ModelRouter.ResolvedModel mockResolved(AgentRole role, String provider, String model, ChatModel chatModel) {
        ChatClient client = chatModel != null ? ChatClient.builder(chatModel).build() : null;
        return new ModelRouter.ResolvedModel(
                role, provider, provider, model, provider, model, false, chatModel, client, client
        );
    }
}
