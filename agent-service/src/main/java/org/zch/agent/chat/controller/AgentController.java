package org.zch.agent.chat.controller;

import dev.langchain4j.data.message.ChatMessage;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.dto.ConversationRequest;
import org.zch.agent.chat.dto.ConversationResponse;
import org.zch.agent.chat.service.AgentApplicationService;
import org.zch.agent.chat.service.ConversationService;
import org.zch.agent.common.api.ApiResponse;
import org.zch.agent.common.security.SecurityHeaders;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/agent")
public class AgentController {
    private final ConversationService conversationService;
    private final AgentApplicationService agentApplicationService;

    @Autowired
    public AgentController(
            AgentApplicationService agentApplicationService,
            ConversationService conversationService
    ) {
        this.agentApplicationService = agentApplicationService;
        this.conversationService = conversationService;
    }

    //
    @PostMapping("/chat")
    public ApiResponse<ConversationResponse> chat(
            @RequestHeader(SecurityHeaders.USER_ID) String userId,
            @Valid @RequestBody ConversationRequest request
    ) {
        List<ChatMessage> messages = agentApplicationService.chat(
                request.userId(),
                request.conversationId(),
                request.message(),
                request.apiKey()
        );
        ConversationResponse response = new ConversationResponse(
                request.conversationId(),
                Instant.now(),
                messages
        );
        return ApiResponse.ok(response);
    }

    @GetMapping("/conversation")
    public ApiResponse<List<Conversation>> listConversations(@RequestHeader(SecurityHeaders.USER_ID) String userId) {
        return ApiResponse.ok(conversationService.listConversation(userId));
    }

//    @GetMapping("/conversation/{conversationId}")
//    public ApiResponse<ConversationResponse> conversation(
//            @RequestHeader(SecurityHeaders.USER_ID) String userId,
//            @PathVariable String conversationId
//    ) {
//        return ApiResponse.ok(agentApplicationService.conversation(userId, conversationId));
//    }
}