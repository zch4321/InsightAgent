package org.zch.agent.data.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.zch.agent.data.dto.ActiveUsersResponse;
import org.zch.agent.data.dto.MetricPointResponse;
import org.zch.agent.data.dto.MetricValueResponse;
import org.zch.agent.data.dto.TrendsResponse;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

@Service
public class RealtimeMetricService {

    private static final long ONE_MINUTE_MS = 60_000L;
    private static final long FIVE_MINUTES_MS = 5 * ONE_MINUTE_MS;
    private static final int RECENT_WINDOW_LOOKBACK = 3;

    private final StringRedisTemplate redisTemplate;
    private final Clock clock;

    @Autowired
    public RealtimeMetricService(StringRedisTemplate redisTemplate) {
        this(redisTemplate, Clock.systemUTC());
    }

    RealtimeMetricService(StringRedisTemplate redisTemplate, Clock clock) {
        this.redisTemplate = redisTemplate;
        this.clock = clock;
    }

    public MetricValueResponse currentPv() {
        return latestStringMetric("pv", ONE_MINUTE_MS);
    }

    public MetricValueResponse currentUv() {
        return latestStringMetric("uv", FIVE_MINUTES_MS);
    }

    public MetricValueResponse currentTokens() {
        return latestStringMetric("tokens", ONE_MINUTE_MS);
    }

    public ActiveUsersResponse activeUsers() {
        long fallbackWindowEnd = lastCompletedWindowEnd(FIVE_MINUTES_MS);
        for (int offset = 0; offset < RECENT_WINDOW_LOOKBACK; offset++) {
            long windowEnd = fallbackWindowEnd - offset * FIVE_MINUTES_MS;
            String key = "realtime:active-users:" + windowEnd;
            if (Boolean.TRUE.equals(redisTemplate.hasKey(key))) {
                Set<String> users = redisTemplate.opsForSet().members(key);
                return new ActiveUsersResponse(windowEnd, users == null ? List.of() : users.stream().sorted().toList());
            }
        }
        return new ActiveUsersResponse(fallbackWindowEnd, List.of());
    }

    public TrendsResponse trends(String type, String range) {
        String normalizedType = "tokens".equalsIgnoreCase(type) ? "tokens" : "conversation";
        String metric = "tokens".equals(normalizedType) ? "tokens" : "pv";
        int minutes = parseMinuteRange(range);
        long lastWindowEnd = lastCompletedWindowEnd(ONE_MINUTE_MS);
        List<MetricPointResponse> points = IntStream.range(0, minutes)
                .mapToObj(offset -> lastWindowEnd - (long) (minutes - 1 - offset) * ONE_MINUTE_MS)
                .map(windowEnd -> new MetricPointResponse(windowEnd, readLong("realtime:" + metric + ":" + windowEnd)))
                .toList();
        return new TrendsResponse(normalizedType, minutes + "m", points);
    }

    private MetricValueResponse latestStringMetric(String metric, long windowSizeMs) {
        long fallbackWindowEnd = lastCompletedWindowEnd(windowSizeMs);
        for (int offset = 0; offset < RECENT_WINDOW_LOOKBACK; offset++) {
            long windowEnd = fallbackWindowEnd - offset * windowSizeMs;
            String value = redisTemplate.opsForValue().get("realtime:" + metric + ":" + windowEnd);
            if (value != null && !value.isBlank()) {
                return new MetricValueResponse(windowEnd, parseLongOrZero(value));
            }
        }
        return new MetricValueResponse(fallbackWindowEnd, 0);
    }

    private long readLong(String key) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || value.isBlank()) {
            return 0;
        }
        return parseLongOrZero(value);
    }

    private long parseLongOrZero(String value) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private int parseMinuteRange(String range) {
        if (range == null || !range.endsWith("m")) {
            return 30;
        }
        try {
            int minutes = Integer.parseInt(range.substring(0, range.length() - 1));
            return minutes > 0 ? minutes : 30;
        } catch (NumberFormatException ex) {
            return 30;
        }
    }

    private long lastCompletedWindowEnd(long windowSizeMs) {
        long nowMs = clock.millis();
        return (nowMs / windowSizeMs) * windowSizeMs;
    }
}