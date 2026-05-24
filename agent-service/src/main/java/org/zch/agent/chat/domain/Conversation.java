package org.zch.agent.chat.domain;

import dev.langchain4j.data.message.ChatMessage;

import java.util.List;

public record Conversation(
        String id,
        String userId,
        String name,
        List<ChatMessage> messages
) {
}
