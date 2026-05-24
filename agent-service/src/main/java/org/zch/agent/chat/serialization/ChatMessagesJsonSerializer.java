package org.zch.agent.chat.serialization;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageJsonCodec;
import dev.langchain4j.data.message.JacksonChatMessageJsonCodec;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonToken;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

public class ChatMessagesJsonSerializer extends ValueSerializer<List<ChatMessage>> {

    private static final ChatMessageJsonCodec CODEC = new JacksonChatMessageJsonCodec();
    private static final JsonMapper JSON_MAPPER = JsonMapper.builder().build();

    @Override
    public void serialize(List<ChatMessage> value, JsonGenerator gen, SerializationContext ctxt) throws JacksonException {
        if (value == null) {
            gen.writeNull();
            return;
        }
        gen.writeTree(JSON_MAPPER.readTree(CODEC.messagesToJson(value)));
    }

    @Override
    public void serializeWithType(List<ChatMessage> value, JsonGenerator gen, SerializationContext ctxt, TypeSerializer typeSer) throws JacksonException {
        if (value == null) {
            gen.writeNull();
            return;
        }

        JsonNode messagesNode = JSON_MAPPER.readTree(CODEC.messagesToJson(value));
        WritableTypeId typeId = typeSer.writeTypePrefix(gen, ctxt, typeSer.typeId(value, JsonToken.START_ARRAY));
        for (JsonNode messageNode : messagesNode) {
            gen.writeTree(messageNode);
        }
        typeSer.writeTypeSuffix(gen, ctxt, typeId);
    }
}

