package org.zch.agent.chat.dto;

public record ConversationRequest(
        String conversationId,
        String userId,
        String message,
        String apiKey
) {

}
