package com.javastudysysm.agent.ai.graph;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.sandbox.DockerJavaSandbox;
import com.javastudysysm.agent.ai.sandbox.SandboxProperties;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.entity.ExerciseQuestionEntity;
import com.javastudysysm.agent.mapper.AgentRunMapper;
import com.javastudysysm.agent.mapper.AgentStepMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class GradingGraphTest {

    @Test
    void shouldDetectCompileErrorInSandboxAndFlagAutoErrorBook() {
        SandboxProperties sandboxProps = new SandboxProperties();
        sandboxProps.setEnabled(true);
        sandboxProps.setAllowLocalFallback(true);
        sandboxProps.setDockerBin("non-existent-docker-binary-for-unit-test");
        DockerJavaSandbox sandbox = new DockerJavaSandbox(sandboxProps);

        ObjectMapper objectMapper = new ObjectMapper();
        AgentTraceService traceService = new AgentTraceService(
                Mockito.mock(AgentRunMapper.class),
                Mockito.mock(AgentStepMapper.class),
                objectMapper
        );

        // 即使模型误给高分，沙箱编译失败也应强制校正为未通过且分数 <= 45
        String overOptimisticAiJson = """
                {"correct":true,"score":90,"summary":"看起来不错","feedbackMarkdown":"### 反馈","referenceAnswerMarkdown":"```java\\n```","suggestions":["修复编译"]}
                """;
        ChatModel examinerChatModel = Mockito.mock(ChatModel.class);
        when(examinerChatModel.call(any(Prompt.class)))
                .thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(overOptimisticAiJson)))));
        ChatClient taskClient = ChatClient.builder(examinerChatModel).build();

        ModelRouter modelRouter = Mockito.mock(ModelRouter.class);
        when(modelRouter.resolve(AgentRole.EXAMINER)).thenReturn(new ModelRouter.ResolvedModel(
                AgentRole.EXAMINER, "deepseek", "DeepSeek", "deepseek-chat",
                "deepseek", "deepseek-chat", false, examinerChatModel, taskClient, taskClient
        ));

        ExerciseQuestionEntity question = new ExerciseQuestionEntity();
        question.setId(1L);
        question.setCategoryCode("syntax");
        question.setDifficulty("easy");
        question.setTitle("打印信息");
        question.setPrompt("请打印 Hello");

        GradingGraph graph = new GradingGraph(sandbox, modelRouter, traceService, objectMapper);
        GradingGraph.GradingGraphOutput output = graph.execute(
                1L, question, "public class Bad { public static void main(String[] args) { int x = \"wrong\"; } }"
        );

        assertThat(output.sandboxResult().executed()).isTrue();
        assertThat(output.sandboxResult().compiled()).isFalse();
        assertThat(output.evaluation().correct()).isFalse();
        assertThat(output.evaluation().score()).isLessThanOrEqualTo(45);
        assertThat(output.shouldAddErrorBook()).isTrue();
        assertThat(output.diagnosisNote()).contains("编译错误");
    }
}
