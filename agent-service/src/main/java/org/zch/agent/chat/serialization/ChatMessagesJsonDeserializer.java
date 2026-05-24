package org.zch.agent.chat.serialization;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageJsonCodec;
import dev.langchain4j.data.message.JacksonChatMessageJsonCodec;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.jsontype.TypeDeserializer;

import java.util.List;

public class ChatMessagesJsonDeserializer extends ValueDeserializer<List<ChatMessage>> {

    private static final ChatMessageJsonCodec CODEC = new JacksonChatMessageJsonCodec();

    @Override
    public List<ChatMessage> deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
        return toMessages(p.readValueAsTree());
    }

    @Override
    public Object deserializeWithType(JsonParser p, DeserializationContext ctxt, TypeDeserializer typeDeserializer) throws JacksonException {
        return toMessages(p.readValueAsTree());
    }

    private List<ChatMessage> toMessages(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }

        JsonNode messagesNode = node;
        if (messagesNode.isArray() && messagesNode.size() >= 2 && messagesNode.get(0).isTextual()) {
            messagesNode = messagesNode.get(1);
        }
        if (messagesNode.isArray() && messagesNode.size() == 1 && messagesNode.get(0).isArray()) {
            messagesNode = messagesNode.get(0);
        }

        return CODEC.messagesFromJson(messagesNode.toString());
    }
}

