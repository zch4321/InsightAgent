package org.zch.agent.chat.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.zch.agent.chat.dto.ChatRequest;
import org.zch.agent.chat.dto.ChatResponse;
import org.zch.agent.chat.dto.ConversationResponse;
import org.zch.agent.chat.service.AgentApplicationService;
import org.zch.agent.common.api.ApiResponse;
import org.zch.agent.common.security.SecurityHeaders;

import java.util.List;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentApplicationService agentApplicationService;

    public AgentController(AgentApplicationService agentApplicationService) {
        this.agentApplicationService = agentApplicationService;
    }

    @PostMapping("/chat")
    public ApiResponse<ChatResponse> chat(
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @Valid @RequestBody ChatRequest request
    ) {
        return ApiResponse.ok(agentApplicationService.chat(userId, request));
    }

    @GetMapping("/history")
    public ApiResponse<List<ConversationResponse>> history(@RequestHeader(SecurityHeaders.USER_ID) String userId) {
        return ApiResponse.ok(agentApplicationService.history(userId));
    }

    @GetMapping("/conversation/{conversationId}")
    public ApiResponse<ConversationResponse> conversation(
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @PathVariable String conversationId
    ) {
        return ApiResponse.ok(agentApplicationService.conversation(userId, conversationId));
    }
}