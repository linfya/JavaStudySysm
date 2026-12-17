package com.javastudysysm.agent.ai.graph;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.mapper.AgentRunMapper;
import com.javastudysysm.agent.mapper.AgentStepMapper;
import com.javastudysysm.agent.mapper.ErrorBookItemMapper;
import com.javastudysysm.agent.mapper.ExerciseQuestionMapper;
import com.javastudysysm.agent.mapper.StudyPlanMapper;
import com.javastudysysm.agent.service.LearnerMasteryService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudyPlanGraphTest {

    @Test
    void shouldRetryGenerateNodeWhenFirstPlanFailsValidation() {
        ModelRouter modelRouter = Mockito.mock(ModelRouter.class);
        LearnerMasteryService masteryService = Mockito.mock(LearnerMasteryService.class);
        ErrorBookItemMapper errorBookMapper = Mockito.mock(ErrorBookItemMapper.class);
        ExerciseQuestionMapper questionMapper = Mockito.mock(ExerciseQuestionMapper.class);
        StudyPlanMapper planMapper = Mockito.mock(StudyPlanMapper.class);
        ObjectMapper objectMapper = new ObjectMapper();
        AgentTraceService traceService = new AgentTraceService(
                Mockito.mock(AgentRunMapper.class),
                Mockito.mock(AgentStepMapper.class),
                objectMapper
        );

        when(masteryService.buildProfileTextForAgent(anyLong(), anyInt())).thenReturn("并发掌握度 30%");
        when(errorBookMapper.findByUserId(anyLong())).thenReturn(List.of());
        when(planMapper.selectByUserIdOrderByStatusAndCreatedAtDesc(anyLong())).thenReturn(List.of());

        // 第 1 次返回不合法计划（仅 1 个阶段，不满足 3~5 阶段约束）
        String invalidJson = """
                {"title":"不完整计划","summary":"测试","estimatedWeeks":6,"phases":[
                  {"title":"唯一阶段","description":"描述","tasks":["任务1"]}
                ]}
                """;
        // 第 2 次收到校验反馈后返回合法的 3 阶段计划
        String validJson = """
                {"title":"Java 并发与 Spring Boot 进阶计划","summary":"先补并发再做项目","estimatedWeeks":8,"phases":[
                  {"title":"阶段一：Java 并发补强","description":"掌握 JUC","tasks":["学习线程池","掌握锁机制","完成 3 道并发题"]},
                  {"title":"阶段二：Spring Boot 核心","description":"掌握 Web 开发","tasks":["理解自动装配","开发 REST 接口","集成 MyBatis-Plus"]},
                  {"title":"阶段三：综合实战","description":"项目落地","tasks":["设计数据库","编写单元测试","部署联调"]}
                ]}
                """;

        ChatModel plannerChatModel = Mockito.mock(ChatModel.class);
        when(plannerChatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(invalidJson)))))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(validJson)))));

        ChatClient taskClient = ChatClient.builder(plannerChatModel).build();
        when(modelRouter.resolve(AgentRole.PLANNER)).thenReturn(new ModelRouter.ResolvedModel(
                AgentRole.PLANNER, "dashscope", "通义千问", "qwen-max",
                "dashscope", "qwen-max", false, plannerChatModel, taskClient, taskClient
        ));

        StudyPlanGraph graph = new StudyPlanGraph(
                modelRouter, traceService, masteryService, errorBookMapper, questionMapper, planMapper,
                objectMapper, new SimpleAsyncTaskExecutor()
        );

        StudyPlanGraph.StudyPlanGraphOutput output = graph.execute(1L, "熟悉面向对象", "冲击 Java 后端实习", 4, "2-4 小时");

        assertThat(output.runId()).startsWith("run_");
        assertThat(output.plan().title()).isEqualTo("Java 并发与 Spring Boot 进阶计划");
        assertThat(output.plan().phases()).hasSize(3);
        // 验证 StateGraph 条件边确实触发了第 2 轮重试
        verify(plannerChatModel, times(2)).call(any(Prompt.class));
    }
}
