package org.zch.agent.user.dto;

import jakarta.validation.constraints.PositiveOrZero;

public record UsageUpdateRequest(@PositiveOrZero long tokensUsed) {
}