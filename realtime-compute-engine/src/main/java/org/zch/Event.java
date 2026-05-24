package org.zch;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class Event {
    private String source;
    private String userId;
    private String eventType;
    private String event;
    private String itemId;
    private long tokensUsed;
    private String model;
    private long responseTime;
    private long timestamp;

    public Event() {
    }

    public Event(String userId, String event, String itemId, long timestamp) {
        this.userId = userId;
        this.event = event;
        this.eventType = event;
        this.itemId = itemId;
        this.timestamp = timestamp;
    }

    public boolean isConversationEvent() {
        return "conversation".equals(eventType) || "conversation".equals(event);
    }

    @Override
    public String toString() {
        return "Event{" +
                "source='" + source + '\'' +
                ", userId='" + userId + '\'' +
                ", eventType='" + eventType + '\'' +
                ", event='" + event + '\'' +
                ", itemId='" + itemId + '\'' +
                ", tokensUsed=" + tokensUsed +
                ", model='" + model + '\'' +
                ", responseTime=" + responseTime +
                ", timestamp=" + timestamp +
                '}';
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getEvent() {
        return event;
    }

    public void setEvent(String event) {
        this.event = event;
    }

    public String getItemId() {
        return itemId;
    }

    public void setItemId(String itemId) {
        this.itemId = itemId;
    }

    public long getTokensUsed() {
        return tokensUsed;
    }

    public void setTokensUsed(long tokensUsed) {
        this.tokensUsed = tokensUsed;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public long getResponseTime() {
        return responseTime;
    }

    public void setResponseTime(long responseTime) {
        this.responseTime = responseTime;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }
}
