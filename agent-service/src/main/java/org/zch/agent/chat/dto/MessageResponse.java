package org.zch.agent.chat.dto;

import java.time.Instant;

public record MessageResponse(
        String messageId,
        String role,
        String content,
        Instant createdAt
) {
}