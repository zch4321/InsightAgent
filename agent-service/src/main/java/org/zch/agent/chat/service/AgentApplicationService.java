package org.zch.agent.chat.service;

import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.openai.OpenAiChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.zch.agent.chat.domain.Conversation;


import java.util.ArrayList;
import java.util.List;

@Service
public class AgentApplicationService {

    private static final Logger log = LoggerFactory.getLogger(AgentApplicationService.class);
    private static final String MODEL_NAME = "deepseek-v4-flash";
    private final ConversationService conversationService;

    @Autowired
    public AgentApplicationService(
            ConversationService conversationService
    ) {
        this.conversationService = conversationService;
    }

    public List<ChatMessage> chat(
            String userId,
            String conversationId,
            String userMessage,
            String apikey
    ) {
        ChatModel chatModel = OpenAiChatModel
                .builder()
                .modelName(MODEL_NAME)
                .apiKey(apikey)
                .baseUrl("https://api.deepseek.com")
                .build();
        Conversation conversation = conversationService.getConversation(conversationId)
                .orElseGet(() -> conversationService.createConversation(conversationId, userId));
        List<ChatMessage> messages = conversation.getMessages();
        if (messages == null) {
            messages = new ArrayList<>();
            conversation.setMessages(messages);
        }

        ChatMessage userChatMessage = UserMessage.from(userMessage);
        List<ChatMessage> requestMessages = new ArrayList<>(messages);
        requestMessages.add(userChatMessage);

        log.info("Calling model for conversationId={}, historyMessageCount={}, requestMessageCount={}",
                conversationId,
                messages.size(),
                requestMessages.size());

        ChatResponse response = chatModel.chat(requestMessages);
        messages.add(userChatMessage);
        messages.add(response.aiMessage());
        return conversationService.saveConversation(conversation).getMessages();
    }
}