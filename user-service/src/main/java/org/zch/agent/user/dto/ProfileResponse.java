package org.zch.agent.user.dto;

public record ProfileResponse(
        String userId,
        String username,
        long monthlyTokenLimit,
        long usedTokens
) {
}