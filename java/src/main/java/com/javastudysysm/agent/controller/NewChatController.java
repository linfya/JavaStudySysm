package com.javastudysysm.agent.controller;

import com.javastudysysm.agent.ai.core.AgentEvent;
import com.javastudysysm.agent.dto.chat.ChatStreamRequest;
import com.javastudysysm.agent.dto.common.ApiResponse;
import com.javastudysysm.agent.dto.conversation.ConversationDetailResponse;
import com.javastudysysm.agent.dto.conversation.ConversationSummaryResponse;
import com.javastudysysm.agent.service.AuthService;
import com.javastudysysm.agent.service.ConversationService;
import com.javastudysysm.agent.service.NewChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

import java.util.List;

@RequiredArgsConstructor
@RequestMapping("/api/v1/chat")
@RestController
public class NewChatController {

    private final NewChatService newChatService;
    private final ConversationService conversationService;
    private final AuthService authService;

    @PostMapping(value = "/new", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<String> newChat(@Valid @RequestBody ChatStreamRequest request) {
        return newChatService.newChat(request);
    }

    /**
     * 结构化多 Agent SSE 事件流接口：携带 run_start / agent_start / token / agent_end / run_end 事件。
     */
    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<AgentEvent>> streamChat(@Valid @RequestBody ChatStreamRequest request) {
        return newChatService.streamChatEvents(request)
                .map(event -> ServerSentEvent.<AgentEvent>builder()
                        .event(event.type())
                        .data(event)
                        .build());
    }

    @GetMapping("/skills")
    public ApiResponse<List<ChatSkillItem>> listSkills() {
        return ApiResponse.success(List.of(
                new ChatSkillItem("auto", "智能协同", "由 Router 自动识别意图并调度多 Agent 协同（代码任务自动触发 Reviewer 审查）", ""),
                new ChatSkillItem("java-tutor", "Java 导学", "用于 Java 学习问答、知识讲解与概念梳理", "请以 Java 学习导师的身份回答："),
                new ChatSkillItem("code-generate", "代码生成", "生成可运行 Java 代码，并自动经过 Reviewer 审查把关", "请帮我生成 Java 代码："),
                new ChatSkillItem("code-fix", "代码纠错", "定位报错根因并给出修复方案，附 Reviewer 质量审查", "请帮我分析并修复下面的代码问题："),
                new ChatSkillItem("code-optimize", "代码优化", "从可读性、性能和健壮性优化代码，附 Reviewer 审查", "请帮我优化下面的 Java 代码："),
                new ChatSkillItem("planner-chat", "规划顾问", "结合当前学习计划与错题进度给出个性化学习建议", "请帮我规划 Java 学习路线："),
                new ChatSkillItem("examiner-chat", "出题自测", "结合薄弱错题和知识点现场出题并点评作答", "请给我出几道 Java 练习题：")
        ));
    }

    @GetMapping("/conversations")
    public ApiResponse<List<ConversationSummaryResponse>> listConversations(
            @RequestParam(value = "clientId", required = false) String clientId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(conversationService.listConversations(userId));
    }

    @GetMapping("/conversations/{conversationId}/messages")
    public ApiResponse<ConversationDetailResponse> getConversationDetail(
            @PathVariable Long conversationId,
            @RequestParam(value = "clientId", required = false) String clientId) {
        Long userId = authService.getCurrentSession().getUserId();
        return ApiResponse.success(conversationService.getConversationDetail(userId, conversationId));
    }

    @DeleteMapping("/conversations/{conversationId}")
    public ApiResponse<Void> deleteConversation(
            @PathVariable Long conversationId,
            @RequestParam(value = "clientId", required = false) String clientId) {
        Long userId = authService.getCurrentSession().getUserId();
        conversationService.deleteConversation(userId, conversationId);
        return ApiResponse.success(null);
    }

    public record ChatSkillItem(String code, String name, String description, String promptPrefix) {
    }
}
