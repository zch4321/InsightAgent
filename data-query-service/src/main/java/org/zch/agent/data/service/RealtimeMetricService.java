package org.zch.agent.data.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.zch.agent.data.dto.ActiveUsersResponse;
import org.zch.agent.data.dto.MetricPointResponse;
import org.zch.agent.data.dto.MetricValueResponse;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
public class RealtimeMetricService {

    private final StringRedisTemplate redisTemplate;

    public RealtimeMetricService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public MetricValueResponse currentPv() {
        return metricValue("pv", "realtime:pv:" + currentMinuteWindow());
    }

    public MetricValueResponse currentUv() {
        return metricValue("uv", "realtime:uv:" + currentFiveMinuteWindow());
    }

    public MetricValueResponse currentTokens() {
        return metricValue("tokens", "realtime:tokens:" + currentMinuteWindow());
    }

    public ActiveUsersResponse activeUsers() {
        Set<String> users = redisTemplate.opsForSet().members("realtime:active-users:" + currentFiveMinuteWindow());
        return new ActiveUsersResponse(users == null ? List.of() : users.stream().sorted().toList());
    }

    public List<MetricPointResponse> trends(String type, String range) {
        String metric = "tokens".equals(type) ? "tokens" : "pv";
        return java.util.stream.IntStream.rangeClosed(0, 29)
                .mapToObj(offset -> Instant.now().minus(29L - offset, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MINUTES))
                .map(window -> new MetricPointResponse(window.toString(), readLong("realtime:" + metric + ":" + window)))
                .toList();
    }

    private MetricValueResponse metricValue(String metric, String key) {
        return new MetricValueResponse(metric, readLong(key), key.substring(key.lastIndexOf(':') + 1));
    }

    private long readLong(String key) {
        String value = redisTemplate.opsForValue().get(key);
        if (value == null || value.isBlank()) {
            return 0;
        }
        return Long.parseLong(value);
    }

    private Instant currentMinuteWindow() {
        return Instant.now().truncatedTo(ChronoUnit.MINUTES);
    }

    private Instant currentFiveMinuteWindow() {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        long minute = now.atZone(java.time.ZoneOffset.UTC).getMinute();
        return now.minus(minute % 5, ChronoUnit.MINUTES);
    }
}