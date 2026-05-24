package org.zch.agent.chat.dto;

import java.util.List;

public record ConversationSummaryResponse(
        String conversationId,
        String name,
        List<MessageResponse> messages
) {
}

