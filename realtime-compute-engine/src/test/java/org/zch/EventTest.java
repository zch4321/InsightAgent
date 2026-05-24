package org.zch;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void parsesPrdConversationEvent() throws Exception {
        String json = """
                {
                  "source": "agent-service",
                  "userId": "u123",
                  "eventType": "conversation",
                  "tokensUsed": 150,
                  "model": "deepseek-v4-flash",
                  "responseTime": 860,
                  "timestamp": 1716900000000,
                  "extra": "ignored"
                }
                """;

        Event event = mapper.readValue(json, Event.class);

        assertTrue(event.isConversationEvent());
        assertEquals("agent-service", event.getSource());
        assertEquals("u123", event.getUserId());
        assertEquals(150L, event.getTokensUsed());
        assertEquals("deepseek-v4-flash", event.getModel());
        assertEquals(860L, event.getResponseTime());
        assertEquals(1716900000000L, event.getTimestamp());
    }

    @Test
    void remainsCompatibleWithLegacyEventField() throws Exception {
        Event event = mapper.readValue("{\"userId\":\"u1\",\"event\":\"conversation\",\"timestamp\":1}", Event.class);

        assertTrue(event.isConversationEvent());
        assertEquals("conversation", event.getEvent());
    }
}

