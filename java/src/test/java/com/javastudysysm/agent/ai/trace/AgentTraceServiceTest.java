package com.javastudysysm.agent.ai.trace;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.javastudysysm.agent.ai.core.TokenUsage;
import com.javastudysysm.agent.ai.model.AgentRole;
import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.entity.AgentRunEntity;
import com.javastudysysm.agent.entity.AgentStepEntity;
import com.javastudysysm.agent.mapper.AgentRunMapper;
import com.javastudysysm.agent.mapper.AgentStepMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AgentTraceServiceTest {

    @Test
    void shouldAccumulateTokensAndPersistRunAndStepsOnce() {
        AgentRunMapper runMapper = Mockito.mock(AgentRunMapper.class);
        AgentStepMapper stepMapper = Mockito.mock(AgentStepMapper.class);
        when(runMapper.insert(any(AgentRunEntity.class))).thenReturn(1);
        when(stepMapper.insert(any(AgentStepEntity.class))).thenReturn(1);

        AgentTraceService service = new AgentTraceService(runMapper, stepMapper, new ObjectMapper());
        AgentTraceService.RunContext ctx = service.startRun(10L, 20L, AgentTraceService.WORKFLOW_CHAT, "解释 HashMap 原理");

        ModelRouter.ResolvedModel resolved = new ModelRouter.ResolvedModel(
                AgentRole.TUTOR, "dashscope", "通义千问", "qwen-max",
                "dashscope", "qwen-max", false, null, null, null
        );
        service.recordModelStep(ctx, resolved, AgentTraceService.STEP_TYPE_LLM, AgentTraceService.STATUS_COMPLETED,
                "解释 HashMap 原理", "HashMap 基于数组+链表+红黑树", Map.of("skillCode", "java-tutor"),
                new TokenUsage(100, 200, 300), 1200L);
        service.recordModelStep(ctx, resolved, AgentTraceService.STEP_TYPE_REVIEW, AgentTraceService.STATUS_COMPLETED,
                "审查输出", "通过", null,
                new TokenUsage(50, 30, 80), 400L);

        service.finishRun(ctx, AgentTraceService.STATUS_COMPLETED, "完成", null);
        // 第二次调用应被幂等忽略
        service.finishRun(ctx, AgentTraceService.STATUS_CANCELLED, "取消", null);

        assertThat(ctx.getTotalUsage()).isEqualTo(new TokenUsage(150, 230, 380));
        ArgumentCaptor<AgentStepEntity> stepCaptor = ArgumentCaptor.forClass(AgentStepEntity.class);
        verify(stepMapper, times(2)).insert(stepCaptor.capture());
        assertThat(stepCaptor.getAllValues()).extracting(AgentStepEntity::getSeqNo).containsExactly(1, 2);
        verify(runMapper, times(1)).updateRunFinish(
                eq(ctx.getRunId()),
                eq(AgentTraceService.STATUS_COMPLETED),
                eq("完成"),
                isNull(),
                eq(150),
                eq(230),
                eq(380),
                anyLong(),
                any()
        );
    }

    @Test
    void shouldNotThrowWhenTraceTableMissing() {
        AgentRunMapper runMapper = Mockito.mock(AgentRunMapper.class);
        AgentStepMapper stepMapper = Mockito.mock(AgentStepMapper.class);
        when(runMapper.insert(any(AgentRunEntity.class))).thenThrow(new RuntimeException("Table agent_run doesn't exist"));

        AgentTraceService service = new AgentTraceService(runMapper, stepMapper, new ObjectMapper());
        AgentTraceService.RunContext ctx = service.startRun(1L, null, AgentTraceService.WORKFLOW_STUDY_PLAN, "计划");
        service.finishRun(ctx, AgentTraceService.STATUS_COMPLETED, "ok", null);

        assertThat(ctx.getRunId()).startsWith("run_");
        verify(stepMapper, times(0)).insert(any(AgentStepEntity.class));
        verify(runMapper, times(0)).updateRunFinish(any(), any(), any(), any(), anyInt(), anyInt(), anyInt(), anyLong(), any());
    }
}
