package org.zch.agent.chat.dto;

import java.time.Instant;
import java.util.List;

public record ConversationResponse(
        String conversationId,
        Instant updatedAt,
        List<MessageResponse> messages
) {
}