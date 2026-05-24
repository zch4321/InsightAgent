package org.zch.agent.chat.dto;

import jakarta.validation.constraints.NotBlank;

public record ConversationRequest(
        String conversationId,
        String userId,
        @NotBlank
        String message,
        @NotBlank
        String apiKey
) {

}
