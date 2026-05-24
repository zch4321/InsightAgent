package org.zch.agent.chat.dto;

import dev.langchain4j.data.message.ChatMessage;

import java.time.Instant;
import java.util.List;

public record ConversationResponse(
        String conversationId,
        Instant updatedAt,
        List<ChatMessage> messages
) {
}