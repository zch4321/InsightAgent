package org.zch.agent.common.event;

import java.time.Instant;
import java.util.Map;

public record TrackingEvent(
        String source,
        String userId,
        String eventType,
        Long tokensUsed,
        String model,
        Long responseTime,
        Instant timestamp,
        Map<String, Object> attributes
) {
}