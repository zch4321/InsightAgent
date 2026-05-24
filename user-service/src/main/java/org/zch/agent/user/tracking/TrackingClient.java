package org.zch.agent.user.tracking;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

@Component
public class TrackingClient {

    private static final Logger log = LoggerFactory.getLogger(TrackingClient.class);
    private static final String SOURCE = "user-service";

    private final HttpClient httpClient;
    private final String reportUrl;

    public TrackingClient(@Value("${app.tracking.report-url}") String reportUrl) {
        this.reportUrl = reportUrl;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(1))
                .build();
    }

    public void reportUserEvent(String userId, String eventType) {
        String body = "[{" +
                "\"source\":\"" + SOURCE + "\"," +
                "\"userId\":\"" + escapeJson(userId) + "\"," +
                "\"eventType\":\"" + escapeJson(eventType) + "\"," +
                "\"timestamp\":" + Instant.now().toEpochMilli() +
                "}]";
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(reportUrl))
                    .timeout(Duration.ofSeconds(1))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding())
                    .whenComplete((response, ex) -> {
                        if (ex != null) {
                            log.warn("Failed to report user event eventType={}, userId={}: {}", eventType, userId, ex.getMessage());
                        } else if (response.statusCode() >= 400) {
                            log.warn("Tracking gateway rejected user event eventType={}, userId={}, status={}", eventType, userId, response.statusCode());
                        }
                    });
        } catch (RuntimeException ex) {
            log.warn("Failed to start user event reporting eventType={}, userId={}: {}", eventType, userId, ex.getMessage());
        }
    }

    private String escapeJson(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}


