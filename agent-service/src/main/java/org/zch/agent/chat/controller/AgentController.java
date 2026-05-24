package org.zch.agent.chat.controller;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.zch.agent.chat.domain.Conversation;
import org.zch.agent.chat.dto.ConversationRequest;
import org.zch.agent.chat.dto.ConversationResponse;
import org.zch.agent.chat.dto.ConversationSummaryResponse;
import org.zch.agent.chat.dto.MessageResponse;
import org.zch.agent.chat.service.AgentApplicationService;
import org.zch.agent.chat.service.ConversationService;
import org.zch.agent.common.api.ApiResponse;
import org.zch.agent.common.security.SecurityHeaders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
        String conversationId = StringUtils.hasText(request.conversationId())
                ? request.conversationId()
                : UUID.randomUUID().toString();
        List<ChatMessage> messages = agentApplicationService.chat(
                userId,
                conversationId,
                request.message(),
                request.apiKey()
        );
        ConversationResponse response = new ConversationResponse(
                conversationId,
                Instant.now(),
                toMessageResponses(messages)
        );
        return ApiResponse.ok(response);
    }

    @GetMapping("/conversation")
    public ApiResponse<List<ConversationSummaryResponse>> listConversations(@RequestHeader(SecurityHeaders.USER_ID) String userId) {
        return ApiResponse.ok(conversationService.listConversation(userId).stream().map(this::toConversationSummaryResponse).toList());
    }

//    @GetMapping("/conversation/{conversationId}")
//    public ApiResponse<ConversationResponse> conversation(
//            @RequestHeader(SecurityHeaders.USER_ID) String userId,
//            @PathVariable String conversationId
//    ) {
//        return ApiResponse.ok(agentApplicationService.conversation(userId, conversationId));
//    }

    private ConversationSummaryResponse toConversationSummaryResponse(Conversation conversation) {
        return new ConversationSummaryResponse(
                conversation.getId(),
                conversation.getName(),
                toMessageResponses(conversation.getMessages())
        );
    }

    private List<MessageResponse> toMessageResponses(List<ChatMessage> messages) {
        return messages.stream().map(this::toMessageResponse).toList();
    }

    private MessageResponse toMessageResponse(ChatMessage message) {
        return new MessageResponse(
                null,
                message.type().name().toLowerCase(),
                extractContent(message),
                null
        );
    }

    private String extractContent(ChatMessage message) {
        if (message instanceof UserMessage userMessage) {
            return userMessage.hasSingleText() ? userMessage.singleText() : userMessage.contents().toString();
        }
        if (message instanceof AiMessage aiMessage) {
            return aiMessage.text();
        }
        if (message instanceof SystemMessage systemMessage) {
            return systemMessage.text();
        }
        if (message instanceof ToolExecutionResultMessage toolExecutionResultMessage) {
            return toolExecutionResultMessage.text();
        }
        return message.toString();
    }
}