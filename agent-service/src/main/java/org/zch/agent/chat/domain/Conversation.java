package org.zch.agent.chat.domain;

import dev.langchain4j.data.message.ChatMessage;
import org.zch.agent.chat.serialization.ChatMessagesJsonDeserializer;
import org.zch.agent.chat.serialization.ChatMessagesJsonSerializer;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import java.util.List;

public class Conversation{
    String id;
    String userId;
    String name;
    @JsonSerialize(using = ChatMessagesJsonSerializer.class)
    @JsonDeserialize(using = ChatMessagesJsonDeserializer.class)
    List<ChatMessage> messages;

    public Conversation() {
    }

    public Conversation(String id, String userId, String name, List<ChatMessage> messages) {
        this.id = id;
        this.userId = userId;
        this.name = name;
        this.messages = messages;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public List<ChatMessage> getMessages() {
        return messages;
    }

    public void setMessages(List<ChatMessage> messages) {
        this.messages = messages;
    }
}