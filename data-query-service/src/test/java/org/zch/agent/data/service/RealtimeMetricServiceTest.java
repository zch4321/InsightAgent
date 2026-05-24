package org.zch.agent.data.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.zch.agent.data.dto.ActiveUsersResponse;
import org.zch.agent.data.dto.MetricValueResponse;
import org.zch.agent.data.dto.TrendsResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RealtimeMetricServiceTest {

    private static final long LAST_MINUTE_WINDOW_END = 1_716_900_120_000L;
    private static final long PREVIOUS_MINUTE_WINDOW_END = 1_716_900_060_000L;
    private static final long LAST_FIVE_MINUTE_WINDOW_END = 1_716_900_000_000L;
    private static final long PREVIOUS_FIVE_MINUTE_WINDOW_END = 1_716_899_700_000L;

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private SetOperations<String, String> setOperations;
    private RealtimeMetricService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        setOperations = mock(SetOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        service = new RealtimeMetricService(
                redisTemplate,
                Clock.fixed(Instant.ofEpochMilli(1_716_900_123_456L), ZoneOffset.UTC)
        );
    }

    @Test
    void currentPvUsesLatestExistingCompletedOneMinuteWindow() {
        when(valueOperations.get("realtime:pv:" + LAST_MINUTE_WINDOW_END)).thenReturn(null);
        when(valueOperations.get("realtime:pv:" + PREVIOUS_MINUTE_WINDOW_END)).thenReturn("42");

        MetricValueResponse response = service.currentPv();

        assertThat(response.windowEnd()).isEqualTo(PREVIOUS_MINUTE_WINDOW_END);
        assertThat(response.value()).isEqualTo(42);
    }

    @Test
    void currentTokensReturnsZeroForMissingWindows() {
        MetricValueResponse response = service.currentTokens();

        assertThat(response.windowEnd()).isEqualTo(LAST_MINUTE_WINDOW_END);
        assertThat(response.value()).isZero();
    }

    @Test
    void currentUvUsesFiveMinuteWindow() {
        when(valueOperations.get("realtime:uv:" + LAST_FIVE_MINUTE_WINDOW_END)).thenReturn("18");

        MetricValueResponse response = service.currentUv();

        assertThat(response.windowEnd()).isEqualTo(LAST_FIVE_MINUTE_WINDOW_END);
        assertThat(response.value()).isEqualTo(18);
    }

    @Test
    void activeUsersUsesLatestExistingFiveMinuteSetAndSortsUsers() {
        when(redisTemplate.hasKey("realtime:active-users:" + LAST_FIVE_MINUTE_WINDOW_END)).thenReturn(false);
        when(redisTemplate.hasKey("realtime:active-users:" + PREVIOUS_FIVE_MINUTE_WINDOW_END)).thenReturn(true);
        when(setOperations.members("realtime:active-users:" + PREVIOUS_FIVE_MINUTE_WINDOW_END))
                .thenReturn(Set.of("u456", "u123", "u789"));

        ActiveUsersResponse response = service.activeUsers();

        assertThat(response.windowEnd()).isEqualTo(PREVIOUS_FIVE_MINUTE_WINDOW_END);
        assertThat(response.users()).containsExactly("u123", "u456", "u789");
    }

    @Test
    void trendsReturnsMinutePointsWithMissingWindowsFilledWithZero() {
        when(valueOperations.get("realtime:tokens:" + PREVIOUS_MINUTE_WINDOW_END)).thenReturn("7");
        when(valueOperations.get("realtime:tokens:" + LAST_MINUTE_WINDOW_END)).thenReturn("11");

        TrendsResponse response = service.trends("tokens", "3m");

        assertThat(response.type()).isEqualTo("tokens");
        assertThat(response.range()).isEqualTo("3m");
        assertThat(response.points()).hasSize(3);
        assertThat(response.points().get(0).windowEnd()).isEqualTo(1_716_900_000_000L);
        assertThat(response.points().get(0).value()).isZero();
        assertThat(response.points().get(1).windowEnd()).isEqualTo(PREVIOUS_MINUTE_WINDOW_END);
        assertThat(response.points().get(1).value()).isEqualTo(7);
        assertThat(response.points().get(2).windowEnd()).isEqualTo(LAST_MINUTE_WINDOW_END);
        assertThat(response.points().get(2).value()).isEqualTo(11);
    }
}

