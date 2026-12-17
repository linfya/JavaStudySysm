package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.ai.model.ModelRouter;
import com.javastudysysm.agent.ai.rag.KnowledgeRagService;
import com.javastudysysm.agent.ai.sandbox.DockerJavaSandbox;
import com.javastudysysm.agent.ai.sandbox.SandboxRunResult;
import com.javastudysysm.agent.ai.trace.AgentTraceService;
import com.javastudysysm.agent.dto.agent.AgentRunDetailResponse;
import com.javastudysysm.agent.dto.agent.AgentRunSummaryResponse;
import com.javastudysysm.agent.dto.agent.LearnerProfileResponse;
import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.security.AgentRateLimiter;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.LearnerMasteryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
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
    private final LearnerMasteryService learnerMasteryService;
    private final KnowledgeRagService knowledgeRagService;
    private final DockerJavaSandbox dockerJavaSandbox;
    private final AgentRateLimiter agentRateLimiter;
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

    /**
     * 查询当前学习者的知识点掌握度画像与复习推荐（雷达图数据源）。
     */
    @GetMapping("/profile")
    public ApiResponse<LearnerProfileResponse> getLearnerProfile() {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(learnerMasteryService.getLearnerProfile(userId));
    }

    /**
     * 查询 Redis Stack RAG 向量知识库索引状态。
     */
    @GetMapping("/rag/status")
    public ApiResponse<KnowledgeRagService.RagStatus> getRagStatus() {
        return ApiResponse.success(knowledgeRagService.getStatus());
    }

    /**
     * 一键将知识库有效条目切片并同步到 Redis Stack 向量索引（单用户每 60 秒限 1 次）。
     */
    @PostMapping("/rag/reindex")
    public ApiResponse<KnowledgeRagService.ReindexResult> reindexKnowledgeBase() {
        Long userId = authService.getCurrentSession().getUserId();
        agentRateLimiter.checkLimit("rag_reindex", userId, 1, Duration.ofSeconds(60));
        return ApiResponse.success(knowledgeRagService.reindexAllTopics());
    }

    /**
     * 语义检索预览接口（用于前端知识库 RAG 搜索与答辩演示）。
     */
    @GetMapping("/rag/search")
    public ApiResponse<List<KnowledgeRagService.RetrievedChunk>> searchKnowledgeRag(
            @RequestParam("query") String query,
            @RequestParam(value = "topK", defaultValue = "4") int topK) {
        return ApiResponse.success(knowledgeRagService.search(query, topK));
    }

    /**
     * 查询 Docker Java 代码安全沙箱实时状态。
     */
    @GetMapping("/sandbox/status")
    public ApiResponse<DockerJavaSandbox.SandboxStatus> getSandboxStatus() {
        return ApiResponse.success(dockerJavaSandbox.getStatus());
    }

    /**
     * 在安全沙箱中编译并运行一段 Java 代码（供练习页「运行测试」使用，单用户每分钟限 15 次）。
     */
    @PostMapping("/sandbox/run")
    public ApiResponse<SandboxRunResult> runInSandbox(@RequestBody SandboxRunRequest request) {
        Long userId = authService.getCurrentSession().getUserId();
        agentRateLimiter.checkLimit("sandbox_run", userId, 15, Duration.ofMinutes(1));
        return ApiResponse.success(dockerJavaSandbox.runJavaCode(
                request == null ? null : request.code(),
                request == null ? null : request.stdin()
        ));
    }

    public record SandboxRunRequest(String code, String stdin) {
    }
}
