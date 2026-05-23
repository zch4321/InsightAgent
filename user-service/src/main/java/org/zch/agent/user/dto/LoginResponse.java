package org.zch.agent.user.dto;

public record LoginResponse(
        String accessToken,
        String refreshToken,
        long expiresIn
) {
}