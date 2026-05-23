package org.zch.agent.chat.dto;

public record ChatResponse(
        String conversationId,
        String messageId,
        String reply,
        long tokensUsed,
        String model
) {
}