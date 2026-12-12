package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.dto.agent.AgentRunDetailResponse;
import com.javastudysysm.agent.dto.agent.AgentRunSummaryResponse;
import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 多 Agent 可观测性与模型路由监控接口，供前端可视化面板使用。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/agent")
public class AgentMonitorController {

    private final ModelRouter modelRouter;
    private final AgentTraceService agentTraceService;
    private final AuthService authService;

    /**
     * 查看已配置的多模型厂商状态及各 Agent 角色的模型路由映射。
     */
    @GetMapping("/models")
    public ApiResponse<ModelRouter.ModelCatalogSnapshot> getModelCatalog() {
        return ApiResponse.success(modelRouter.getCatalogSnapshot());
    }

    /**
     * 查询当前用户最近的 Agent 运行记录列表。
     */
    @GetMapping("/runs")
    public ApiResponse<List<AgentRunSummaryResponse>> listRuns(
            @RequestParam(value = "conversationId", required = false) Long conversationId,
            @RequestParam(value = "workflow", required = false) String workflow,
            @RequestParam(value = "limit", defaultValue = "20") int limit) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(agentTraceService.listRuns(userId, conversationId, workflow, limit));
    }

    /**
     * 查询单次 Agent 运行的完整步骤明细（用于协作时间线回放）。
     */
    @GetMapping("/runs/{runId}")
    public ApiResponse<AgentRunDetailResponse> getRunDetail(@PathVariable String runId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(agentTraceService.getRunDetail(userId, runId));
    }
}
